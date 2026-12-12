package com.splitease.common.idempotency;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
@RequiredArgsConstructor
public class IdempotencyCleanupJob {

    private final IdempotencyRepository idempotencyRepository;

    @Scheduled(fixedDelayString = "${app.idempotency.cleanup-interval-ms:3600000}")
    @Transactional
    public void deleteExpiredKeys() {
        idempotencyRepository.deleteByCreatedAtBefore(Instant.now().minus(24, ChronoUnit.HOURS));
    }
}
