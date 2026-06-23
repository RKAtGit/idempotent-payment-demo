package com.jhabindra.research.idempotency.api;

public record PaymentStatusResponse(
        long totalRequests,
        long totalPaymentsCreated,
        long duplicatesPrevented,
        long idempotencyConflicts,
        long storedPayments,
        long storedIdempotencyKeys) {
}
