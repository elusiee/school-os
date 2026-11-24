package com.empuci.school_mgt_system.common.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Rescues broadcasts whose worker died or hung. A claim that has not been
 * renewed for the lease time goes back to PENDING (or is finished if it has
 * already used all its attempts). The delivery ledger means the rescue never
 * re-sends to people who already received the message.
 *
 * Scheduled by {@link AnnouncementWorker}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnnouncementRecoveryService {

    private final AnnouncementBroadcastRepository repository;
    private final AnnouncementRetryPolicy retryPolicy;

    @Value("${app.notifications.worker.lease-minutes:5}")
    private long leaseMinutes;

    public void recoverExpiredClaims() {
        Instant now = Instant.now();
        Instant cutoff = now.minus(Duration.ofMinutes(Math.max(1, leaseMinutes)));

        int requeued = repository.requeueExpired(cutoff, retryPolicy.maxAttempts(), now);
        int gaveUp = repository.failExpired(cutoff, retryPolicy.maxAttempts(), now);

        if (requeued > 0 || gaveUp > 0) {
            log.warn("Announcement recovery: requeued={}, gaveUp={}", requeued, gaveUp);
        }
    }
}
