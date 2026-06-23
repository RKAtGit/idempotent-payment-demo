package com.jhabindra.research.idempotency.repository;

import com.jhabindra.research.idempotency.domain.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, String> {
}
