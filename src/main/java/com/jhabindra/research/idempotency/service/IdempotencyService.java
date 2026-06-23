package com.jhabindra.research.idempotency.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jhabindra.research.idempotency.api.PaymentRequest;
import com.jhabindra.research.idempotency.api.PaymentResponse;
import com.jhabindra.research.idempotency.domain.IdempotencyRecord;
import com.jhabindra.research.idempotency.exception.IdempotencyConflictException;
import com.jhabindra.research.idempotency.repository.IdempotencyRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final IdempotencyRecordRepository repository;
    private final ObjectMapper objectMapper;
    private final PaymentMetrics metrics;

    public String normalizeKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException(
                    "Idempotency-Key header is required for idempotent processing");
        }
        String normalized = idempotencyKey.trim();
        if (normalized.length() > 255) {
            throw new IllegalArgumentException("Idempotency-Key must not exceed 255 characters");
        }
        return normalized;
    }

    public String fingerprint(PaymentRequest request) {
        String canonicalPayload = String.join("\n",
                normalizeText(request.accountId()),
                request.amount().stripTrailingZeros().toPlainString(),
                request.currency().trim().toUpperCase(),
                normalizeText(request.merchantId()));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonicalPayload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public Optional<PaymentResponse> findExisting(String key, String fingerprint) {
        return repository.findById(key).map(record -> {
            if (!record.getRequestFingerprint().equals(fingerprint)) {
                metrics.conflictDetected();
                throw new IdempotencyConflictException(
                        "Idempotency-Key has already been used with a different request payload");
            }
            metrics.duplicatePrevented();
            return deserialize(record.getSerializedResponse()).asDuplicate();
        });
    }

    public void store(String key, String fingerprint, PaymentResponse response) {
        repository.save(IdempotencyRecord.builder()
                .idempotencyKey(key)
                .requestFingerprint(fingerprint)
                .paymentId(response.paymentId())
                .serializedResponse(serialize(response))
                .createdAt(Instant.now())
                .build());
    }

    private String normalizeText(String value) {
        return value.trim();
    }

    private String serialize(PaymentResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize payment response", exception);
        }
    }

    private PaymentResponse deserialize(String serializedResponse) {
        try {
            return objectMapper.readValue(serializedResponse, PaymentResponse.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to deserialize payment response", exception);
        }
    }
}
