package com.empuci.school_mgt_system.common.notification;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Background worker: keeps looking for PENDING announcements and delivers them.
 *
 * <pre>
 * poll every few seconds
 *   claim next due PENDING  -> PROCESSING   (atomic, safe with many instances)
 *   deliver every recipient not yet SENT
 *   all sent          -> COMPLETED
 *   some not sent     -> back to PENDING with back-off, until attempts run out
 *   attempts run out  -> PARTIALLY_FAILED (something was sent) or FAILED
 * </pre>
 *
 * It uses its own small scheduler so a long broadcast can never block the
 * application's other @Scheduled jobs.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnnouncementWorker {

    private final AnnouncementClaimService claimService;
    private final AnnouncementDeliveryProcessor deliveryProcessor;
    private final AnnouncementFinalizationService finalizationService;
    private final AnnouncementRecoveryService recoveryService;

    @Value("${app.notifications.worker.enabled:true}")
    private boolean enabled;

    /** Max broadcasts handled per poll before yielding. */
    @Value("${app.notifications.worker.batch-size:10}")
    private int batchSize;

    @Value("${app.notifications.worker.poll-delay-ms:5000}")
    private long pollDelayMs;

    @Value("${app.notifications.worker.recovery-delay-ms:60000}")
    private long recoveryDelayMs;

    private volatile boolean stopping = false;
    private ThreadPoolTaskScheduler scheduler;

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!enabled) {
            log.info("Announcement worker is disabled (app.notifications.worker.enabled=false)");
            return;
        }

        scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("announcement-worker-");
        scheduler.setRemoveOnCancelPolicy(true);
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(30);
        scheduler.initialize();

        Instant firstRun = Instant.now().plusSeconds(5);
        scheduler.scheduleWithFixedDelay(this::poll, firstRun, Duration.ofMillis(pollDelayMs));
        scheduler.scheduleWithFixedDelay(this::recover, firstRun, Duration.ofMillis(recoveryDelayMs));

        log.info("Announcement worker started (poll={}ms, recovery={}ms, batch={})",
                pollDelayMs, recoveryDelayMs, batchSize);
    }

    @PreDestroy
    public void stop() {
        stopping = true;
        if (scheduler != null) {
            scheduler.shutdown();
        }
    }

    void recover() {
        try {
            recoveryService.recoverExpiredClaims();
        } catch (Exception e) {
            log.error("Announcement recovery failed", e);
        }
    }

    void poll() {
        int processed = 0;

        while (!stopping && processed < batchSize) {
            UUID claimToken = UUID.randomUUID();
            UUID broadcastId;

            try {
                broadcastId = claimService.claimNextPending(claimToken);
            } catch (Exception e) {
                log.error("Announcement worker could not claim work", e);
                return;
            }

            if (broadcastId == null) {
                return;
            }

            processed++;
            processClaim(broadcastId, claimToken);
        }
    }

    private void processClaim(UUID broadcastId, UUID claimToken) {
        log.info("Announcement {}: processing", broadcastId);

        try {
            DeliverySummary summary =
                    deliveryProcessor.process(broadcastId, claimToken, () -> stopping);

            AnnouncementFinalizationService.Outcome outcome =
                    finalizationService.finalizeAfterPass(broadcastId, claimToken, summary);

            log.info("Announcement {}: {} (sent={}, failed={}, pending={})",
                    broadcastId, outcome, summary.sent(), summary.failed(), summary.pending());

        } catch (AnnouncementClaimLostException e) {
            log.warn("Announcement {}: {}", broadcastId, e.getMessage());

        } catch (AnnouncementDeliveryException e) {
            log.error("Announcement {}: permanent failure: {}", broadcastId, e.getMessage());
            safely(() -> finalizationService.failPermanently(
                    broadcastId, claimToken, truncate(e.getMessage())));

        } catch (Exception e) {
            log.error("Announcement {}: processing interrupted", broadcastId, e);
            safely(() -> finalizationService.recordProcessingError(
                    broadcastId, claimToken, truncate(describe(e))));
        }
    }

    /** Never let a bookkeeping failure kill the worker loop; recovery will pick the row up. */
    private void safely(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            log.error("Announcement worker could not record the outcome; lease recovery will handle it", e);
        }
    }

    private static String describe(Exception e) {
        String message = e.getMessage();
        return (message == null || message.isBlank())
                ? e.getClass().getSimpleName()
                : e.getClass().getSimpleName() + ": " + message;
    }

    private static String truncate(String value) {
        if (value == null) return "Unknown error";
        return value.length() > 1000 ? value.substring(0, 1000) : value;
    }
}
