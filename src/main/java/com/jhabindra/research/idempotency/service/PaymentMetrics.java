package com.jhabindra.research.idempotency.service;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

@Component
public class PaymentMetrics {

    private final AtomicLong totalRequests = new AtomicLong();
    private final AtomicLong totalPaymentsCreated = new AtomicLong();
    private final AtomicLong duplicatesPrevented = new AtomicLong();
    private final AtomicLong idempotencyConflicts = new AtomicLong();

    public PaymentMetrics(MeterRegistry registry) {
        Gauge.builder("payments.total.requests", totalRequests, AtomicLong::get)
                .description("Total payment processing requests")
                .register(registry);
        Gauge.builder("payments.total.created", totalPaymentsCreated, AtomicLong::get)
                .description("Total payment records created")
                .register(registry);
        Gauge.builder("payments.duplicates.prevented", duplicatesPrevented, AtomicLong::get)
                .description("Duplicate payments prevented by idempotency")
                .register(registry);
        Gauge.builder("payments.idempotency.conflicts", idempotencyConflicts, AtomicLong::get)
                .description("Idempotency keys reused with different payloads")
                .register(registry);
    }

    public void requestReceived() {
        totalRequests.incrementAndGet();
    }

    public void paymentCreated() {
        totalPaymentsCreated.incrementAndGet();
    }

    public void duplicatePrevented() {
        duplicatesPrevented.incrementAndGet();
    }

    public void conflictDetected() {
        idempotencyConflicts.incrementAndGet();
    }

    public long totalRequests() {
        return totalRequests.get();
    }

    public long totalPaymentsCreated() {
        return totalPaymentsCreated.get();
    }

    public long duplicatesPrevented() {
        return duplicatesPrevented.get();
    }

    public long idempotencyConflicts() {
        return idempotencyConflicts.get();
    }

    public void reset() {
        totalRequests.set(0);
        totalPaymentsCreated.set(0);
        duplicatesPrevented.set(0);
        idempotencyConflicts.set(0);
    }
}
