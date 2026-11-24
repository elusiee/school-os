package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.modules.identity.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class TokenHousekeeper {

    private final RefreshTokenRepository refreshTokenRepository;

    // Runs once every single day at midnight
    @Scheduled(cron = "0 0 0 * * ?")
    @Transactional
    public void clearDeadSessions() {
        log.info("Starting database session pruning worker operation...");

        // Retention Policy: Delete records dead/inactive for more than 7 days
        Instant threshold = Instant.now().minus(7, ChronoUnit.DAYS);
        refreshTokenRepository.purgeExpiredTokens(threshold);

        log.info("Pruning worker finished executing cleanup smoothly.");
    }
}
