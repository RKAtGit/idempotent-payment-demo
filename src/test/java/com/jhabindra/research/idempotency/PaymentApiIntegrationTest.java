package com.jhabindra.research.idempotency;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jhabindra.research.idempotency.api.PaymentRequest;
import com.jhabindra.research.idempotency.repository.IdempotencyRecordRepository;
import com.jhabindra.research.idempotency.repository.PaymentRepository;
import com.jhabindra.research.idempotency.service.PaymentMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private PaymentMetrics metrics;

    private PaymentRequest request;

    @BeforeEach
    void resetState() {
        idempotencyRecordRepository.deleteAll();
        paymentRepository.deleteAll();
        metrics.reset();
        request = new PaymentRequest(
                "account-1001", new BigDecimal("49.99"), "USD", "merchant-2001");
    }

    @Test
    void nonIdempotentModeCreatesDuplicatePayments() throws Exception {
        JsonNode first = postPayment("/payments/mode?mode=non_idempotent", null, request, 201);
        JsonNode second = postPayment("/payments/mode?mode=non_idempotent", null, request, 201);

        assertThat(first.get("paymentId").asText()).isNotEqualTo(second.get("paymentId").asText());
        assertThat(paymentRepository.count()).isEqualTo(2);
    }

    @Test
    void plainPaymentsEndpointIsNonIdempotent() throws Exception {
        JsonNode first = postPayment("/payments", null, request, 201);
        JsonNode second = postPayment("/payments", null, request, 201);

        assertThat(first.get("paymentId").asText()).isNotEqualTo(second.get("paymentId").asText());
        assertThat(paymentRepository.count()).isEqualTo(2);
    }

    @Test
    void idempotentModePreventsDuplicatesAndMarksDuplicateResponse() throws Exception {
        JsonNode first = postPayment("/payments/mode?mode=idempotent", "retry-key", request, 201);
        JsonNode duplicate =
                postPayment("/payments/mode?mode=idempotent", "retry-key", request, 200);

        assertThat(duplicate.get("paymentId").asText()).isEqualTo(first.get("paymentId").asText());
        assertThat(duplicate.get("duplicate").asBoolean()).isTrue();
        assertThat(paymentRepository.count()).isOne();
        assertThat(idempotencyRecordRepository.count()).isOne();
    }

    @Test
    void sameKeyWithDifferentPayloadReturnsConflict() throws Exception {
        postPayment("/payments/mode?mode=idempotent", "conflict-key", request, 201);
        PaymentRequest changed = new PaymentRequest(
                request.accountId(), new BigDecimal("99.99"), request.currency(), request.merchantId());

        mockMvc.perform(post("/payments/mode")
                        .queryParam("mode", "idempotent")
                        .header("Idempotency-Key", "conflict-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changed)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertThat(paymentRepository.count()).isOne();
    }

    @Test
    void statusReportsPreventedDuplicates() throws Exception {
        postPayment("/payments/mode?mode=idempotent", "status-key", request, 201);
        postPayment("/payments/mode?mode=idempotent", "status-key", request, 200);

        mockMvc.perform(get("/payments/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicatesPrevented").value(1))
                .andExpect(jsonPath("$.totalPaymentsCreated").value(1))
                .andExpect(jsonPath("$.storedPayments").value(1));
    }

    @Test
    void actuatorHealthReturnsUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void resetClearsPaymentsIdempotencyRecordsAndMetrics() throws Exception {
        postPayment("/payments/mode?mode=idempotent", "reset-key", request, 201);
        postPayment("/payments/mode?mode=idempotent", "reset-key", request, 200);

        mockMvc.perform(post("/payments/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(0))
                .andExpect(jsonPath("$.totalPaymentsCreated").value(0))
                .andExpect(jsonPath("$.duplicatesPrevented").value(0))
                .andExpect(jsonPath("$.idempotencyConflicts").value(0))
                .andExpect(jsonPath("$.storedPayments").value(0))
                .andExpect(jsonPath("$.storedIdempotencyKeys").value(0));

        assertThat(paymentRepository.count()).isZero();
        assertThat(idempotencyRecordRepository.count()).isZero();
    }

    @Test
    void paymentCanBeRetrievedById() throws Exception {
        JsonNode created = postPayment("/payments", null, request, 201);

        mockMvc.perform(get("/payments/{paymentId}", created.get("paymentId").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").value(created.get("paymentId").asText()))
                .andExpect(jsonPath("$.duplicate").value(false));
    }

    @Test
    void modeAndMetricsEndpointsReturnJson() throws Exception {
        mockMvc.perform(get("/payments/mode"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultMode").value("non_idempotent"))
                .andExpect(jsonPath("$.supportedModes[1]").value("idempotent"));

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names").isArray());
    }

    @Test
    void idempotentModeRequiresAKey() throws Exception {
        mockMvc.perform(post("/payments/mode")
                        .queryParam("mode", "idempotent")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void normalizedEquivalentPayloadIsRecognizedAsDuplicate() throws Exception {
        postPayment("/payments/mode?mode=idempotent", "normalized-key", request, 201);
        PaymentRequest equivalent = new PaymentRequest(
                " account-1001 ", new BigDecimal("49.9900"), "usd", " merchant-2001 ");

        JsonNode duplicate =
                postPayment("/payments/mode?mode=idempotent", "normalized-key", equivalent, 200);

        assertThat(duplicate.get("duplicate").asBoolean()).isTrue();
        assertThat(paymentRepository.count()).isOne();
    }

    private JsonNode postPayment(
            String uri, String idempotencyKey, PaymentRequest body, int expectedStatus)
            throws Exception {
        var requestBuilder = post(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
        if (idempotencyKey != null) {
            requestBuilder.header("Idempotency-Key", idempotencyKey);
        }
        MvcResult result = mockMvc.perform(requestBuilder)
                .andExpect(status().is(expectedStatus))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
