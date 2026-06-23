package com.jhabindra.research.idempotency.service;

import com.jhabindra.research.idempotency.api.PaymentRequest;
import com.jhabindra.research.idempotency.api.PaymentResponse;
import com.jhabindra.research.idempotency.api.PaymentStatusResponse;
import com.jhabindra.research.idempotency.domain.PaymentEntity;
import com.jhabindra.research.idempotency.domain.PaymentStatus;
import com.jhabindra.research.idempotency.domain.ProcessingMode;
import com.jhabindra.research.idempotency.exception.PaymentNotFoundException;
import com.jhabindra.research.idempotency.repository.IdempotencyRecordRepository;
import com.jhabindra.research.idempotency.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final IdempotencyService idempotencyService;
    private final PaymentMetrics metrics;

    @Transactional
    public PaymentResponse process(
            PaymentRequest request, ProcessingMode mode, String idempotencyKey) {
        metrics.requestReceived();
        if (mode == ProcessingMode.NON_IDEMPOTENT) {
            return createPayment(request);
        }

        String key = idempotencyService.normalizeKey(idempotencyKey);
        String fingerprint = idempotencyService.fingerprint(request);
        return idempotencyService.findExisting(key, fingerprint)
                .orElseGet(() -> {
                    PaymentResponse response = createPayment(request);
                    idempotencyService.store(key, fingerprint, response);
                    return response;
                });
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .map(this::toResponse)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    @Transactional(readOnly = true)
    public PaymentStatusResponse status() {
        return new PaymentStatusResponse(
                metrics.totalRequests(),
                metrics.totalPaymentsCreated(),
                metrics.duplicatesPrevented(),
                metrics.idempotencyConflicts(),
                paymentRepository.count(),
                idempotencyRecordRepository.count());
    }

    @Transactional
    public PaymentStatusResponse reset() {
        idempotencyRecordRepository.deleteAllInBatch();
        paymentRepository.deleteAllInBatch();
        metrics.reset();
        return status();
    }

    private PaymentResponse createPayment(PaymentRequest request) {
        PaymentEntity payment = paymentRepository.save(PaymentEntity.builder()
                .paymentId(UUID.randomUUID())
                .accountId(request.accountId().trim())
                .amount(request.amount().stripTrailingZeros())
                .currency(request.currency().trim().toUpperCase())
                .merchantId(request.merchantId().trim())
                .status(PaymentStatus.COMPLETED)
                .createdAt(Instant.now())
                .build());
        metrics.paymentCreated();
        return toResponse(payment);
    }

    private PaymentResponse toResponse(PaymentEntity payment) {
        return new PaymentResponse(
                payment.getPaymentId(),
                payment.getAccountId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getMerchantId(),
                payment.getStatus(),
                payment.getCreatedAt(),
                false);
    }
}
