package com.empuci.school_mgt_system.modules.admin.service.discovery;

import com.empuci.school_mgt_system.modules.admin.repository.discovery.SchoolDiscoveryChallengeRepository;
import com.empuci.school_mgt_system.modules.admin.repository.discovery.SchoolDiscoverySessionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Removes expired discovery challenges and sessions after a short retention window. */
@Component
@Slf4j
public class SchoolDiscoveryCleanup {

    private final SchoolDiscoveryChallengeRepository challenges;
    private final SchoolDiscoverySessionRepository sessions;
    private final SchoolDiscoveryProperties properties;

    public SchoolDiscoveryCleanup(SchoolDiscoveryChallengeRepository challenges,
                                  SchoolDiscoverySessionRepository sessions,
                                  SchoolDiscoveryProperties properties) {
        this.challenges = challenges;
        this.sessions = sessions;
        this.properties = properties;
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional(transactionManager = "adminTransactionManager")
    public void purgeExpired() {
        Instant threshold = Instant.now().minusSeconds(properties.getCleanupRetentionHours() * 3600L);
        int sessionRows = sessions.deleteExpired(threshold);
        int challengeRows = challenges.deleteExpired(threshold);
        if (sessionRows > 0 || challengeRows > 0) {
            log.info("Purged {} expired school discovery sessions and {} challenges",
                    sessionRows, challengeRows);
        }
    }
}
