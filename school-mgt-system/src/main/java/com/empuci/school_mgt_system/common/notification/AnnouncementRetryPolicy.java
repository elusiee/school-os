package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast.BroadcastStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/** How many times a broadcast is tried, and how long to wait between tries. */
@Component
public class AnnouncementRetryPolicy {

    private final int maxAttempts;
    private final Duration baseDelay;
    private final Duration maxDelay;

    public AnnouncementRetryPolicy(
            @Value("${app.notifications.worker.max-attempts:5}") int maxAttempts,
            @Value("${app.notifications.worker.retry-base-delay-seconds:60}") long baseDelaySeconds,
            @Value("${app.notifications.worker.retry-max-delay-seconds:3600}") long maxDelaySeconds
    ) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.baseDelay = Duration.ofSeconds(Math.max(1, baseDelaySeconds));
        this.maxDelay = Duration.ofSeconds(Math.max(1, maxDelaySeconds));
    }

    public int maxAttempts() {
        return maxAttempts;
    }

    /** @param attemptsMade attempts already used, including the one that just ended */
    public boolean canRetry(int attemptsMade) {
        return attemptsMade < maxAttempts;
    }

    /** Exponential back-off: base, 2x base, 4x base ... capped at maxDelay. */
    public Instant nextAttemptAt(int attemptsMade, Instant now) {
        int exponent = Math.min(Math.max(attemptsMade - 1, 0), 20);
        long seconds = Math.min(
                baseDelay.getSeconds() * (1L << exponent),
                maxDelay.getSeconds()
        );
        return now.plusSeconds(seconds);
    }

    /** Final status once no more attempts will be made. */
    public static BroadcastStatus finalStatus(long sent, long failedOrPending) {
        if (failedOrPending <= 0 && sent > 0) {
            return BroadcastStatus.COMPLETED;
        }
        return sent > 0 ? BroadcastStatus.PARTIALLY_FAILED : BroadcastStatus.FAILED;
    }
}
