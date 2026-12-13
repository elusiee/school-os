package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class CmsArticlePublishingScheduler {

    private final CmsArticlePublishingTxService txService;

    @Value("${app.cms.scheduler.enabled:false}")
    private boolean enabled;

    @Value("${app.cms.scheduler.batch-size:20}")
    private int batchSize;

    @Value("${app.cms.scheduler.claim-lease-seconds:120}")
    private int leaseSeconds;

    @Value("${app.cms.scheduler.max-attempts-default:5}")
    private int maxAttemptsDefault;

    @Scheduled(fixedDelayString = "${app.cms.scheduler.fixed-delay-ms:60000}")
    public void run() {
        if (!enabled) return;
        OffsetDateTime now = OffsetDateTime.now();
        try {
            txService.recoverExpiredClaims(now, maxAttemptsDefault);
        } catch (Exception e) {
            log.warn("CMS scheduler: expired-claim recovery failed: {}", e.getMessage());
        }

        List<UUID> claimed;
        try {
            claimed = txService.claimDueArticles(now, batchSize, leaseSeconds, maxAttemptsDefault);
        } catch (Exception e) {
            log.warn("CMS scheduler: claim phase failed: {}", e.getMessage());
            return;
        }

        for (UUID attemptId : claimed) {
            try {
                txService.promoteClaimedAttempt(attemptId, OffsetDateTime.now());
            } catch (Exception e) {
                log.warn("CMS scheduler: promote failed for attempt {}: {}", attemptId, e.getMessage());
                try {
                    txService.recordFailure(attemptId, e.getMessage(), OffsetDateTime.now(), maxAttemptsDefault);
                } catch (Exception inner) {
                    log.error("CMS scheduler: failure recording failed for attempt {}: {}", attemptId, inner.getMessage());
                }
            }
        }
    }
}
