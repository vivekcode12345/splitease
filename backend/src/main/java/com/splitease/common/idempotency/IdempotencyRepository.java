package com.splitease.common.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord> findByUserIdAndIdempotencyKeyAndEndpoint(
            Long userId,
            String idempotencyKey,
            String endpoint);

    long countByUserIdAndEndpoint(Long userId, String endpoint);

    long deleteByCreatedAtBefore(Instant cutoff);
}
