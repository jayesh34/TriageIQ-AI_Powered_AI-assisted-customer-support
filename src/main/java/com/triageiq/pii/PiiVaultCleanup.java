package com.triageiq.pii;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PiiVaultCleanup {
    private static final Logger log = LoggerFactory.getLogger(PiiVaultCleanup.class);

    private final PiiTokenVaultRepository repository;

    public PiiVaultCleanup(PiiTokenVaultRepository repository) {
        this.repository = repository;
    }

    @Scheduled(fixedDelayString = "${triageiq.pii.cleanup-interval:3600000}")
    @Transactional
    public void deleteExpiredTokens() {
        int deleted = repository.deleteExpired(Instant.now());
        if (deleted > 0) {
            log.info("Deleted {} expired PII vault entries", deleted);
        }
    }
}
