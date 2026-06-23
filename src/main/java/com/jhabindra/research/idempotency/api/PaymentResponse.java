package com.jhabindra.research.idempotency.api;

import com.jhabindra.research.idempotency.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID paymentId,
        String accountId,
        BigDecimal amount,
        String currency,
        String merchantId,
        PaymentStatus status,
        Instant createdAt,
        boolean duplicate) {

    public PaymentResponse asDuplicate() {
        return new PaymentResponse(
                paymentId, accountId, amount, currency, merchantId, status, createdAt, true);
    }
}
