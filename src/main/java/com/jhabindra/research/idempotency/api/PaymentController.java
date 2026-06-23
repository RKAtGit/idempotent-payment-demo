package com.jhabindra.research.idempotency.api;

import com.jhabindra.research.idempotency.domain.ProcessingMode;
import com.jhabindra.research.idempotency.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    public ResponseEntity<PaymentResponse> createNonIdempotent(
            @Valid @RequestBody PaymentRequest request) {
        PaymentResponse response =
                paymentService.process(request, ProcessingMode.NON_IDEMPOTENT, null);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/mode")
    public ResponseEntity<PaymentResponse> createWithMode(
            @Valid @RequestBody PaymentRequest request,
            @RequestParam ProcessingMode mode,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        PaymentResponse response = paymentService.process(request, mode, idempotencyKey);
        HttpStatus status = response.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/mode")
    public Map<String, Object> modes() {
        return Map.of(
                "defaultMode", ProcessingMode.NON_IDEMPOTENT.value(),
                "supportedModes", List.of(
                        ProcessingMode.NON_IDEMPOTENT.value(),
                        ProcessingMode.IDEMPOTENT.value()));
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse getPayment(@PathVariable UUID paymentId) {
        return paymentService.get(paymentId);
    }

    @GetMapping("/status")
    public PaymentStatusResponse status() {
        return paymentService.status();
    }

    @PostMapping("/reset")
    public PaymentStatusResponse reset() {
        return paymentService.reset();
    }
}
