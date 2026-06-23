package com.jhabindra.research.idempotency.repository;

import com.jhabindra.research.idempotency.domain.PaymentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PaymentRepository extends JpaRepository<PaymentEntity, UUID> {
}
