package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast.BroadcastStatus;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementDelivery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Decides what happens to a broadcast after a worker pass:
 * done (COMPLETED), try again later (back to PENDING), or give up
 * (PARTIALLY_FAILED / FAILED). Every write is guarded by the claim token, so a
 * worker that lost its lease cannot overwrite the new owner's result.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnnouncementFinalizationService {

    public enum Outcome {
        COMPLETED, REQUEUED, PARTIALLY_FAILED, FAILED, CLAIM_LOST
    }

    private final AnnouncementBroadcastRepository repository;
    private final AnnouncementDeliveryRepository deliveryRepository;
    private final AnnouncementRetryPolicy retryPolicy;

    /** Called after every delivery in the ledger has been attempted (or the worker was asked to stop). */
    public Outcome finalizeAfterPass(UUID broadcastId, UUID claimToken, DeliverySummary summary) {
        Instant now = Instant.now();

        if (summary.fullyDelivered()) {
            return repository.markCompleted(broadcastId, claimToken, now) > 0
                    ? Outcome.COMPLETED
                    : Outcome.CLAIM_LOST;
        }

        long notDelivered = summary.failed() + summary.pending();
        String error = notDelivered + " of " + summary.total()
                + " delivery(s) not delivered yet";
        return retryOrGiveUp(broadcastId, claimToken, summary.sent(), notDelivered, error, now);
    }

    /** Something unexpected broke mid-pass. The ledger makes a retry safe, so try again later. */
    public Outcome recordProcessingError(UUID broadcastId, UUID claimToken, String error) {
        long sent = deliveryRepository.countByBroadcastIdAndStatus(
                broadcastId, AnnouncementDelivery.DeliveryStatus.SENT);
        return retryOrGiveUp(broadcastId, claimToken, sent, 1, error, Instant.now());
    }

    /** A problem a retry cannot fix (no recipients, bad template variable...). */
    public Outcome failPermanently(UUID broadcastId, UUID claimToken, String error) {
        return repository.markFinished(
                broadcastId, claimToken, BroadcastStatus.FAILED.name(), error, Instant.now()) > 0
                ? Outcome.FAILED
                : Outcome.CLAIM_LOST;
    }

    private Outcome retryOrGiveUp(
            UUID broadcastId,
            UUID claimToken,
            long sent,
            long notDelivered,
            String error,
            Instant now
    ) {
        int attempts = repository.findAttemptCount(broadcastId).orElse(Integer.MAX_VALUE);

        if (retryPolicy.canRetry(attempts)) {
            Instant next = retryPolicy.nextAttemptAt(attempts, now);
            String message = error + " (attempt " + attempts + "/" + retryPolicy.maxAttempts()
                    + "; will retry)";
            return repository.requeueForRetry(broadcastId, claimToken, message, next, now) > 0
                    ? Outcome.REQUEUED
                    : Outcome.CLAIM_LOST;
        }

        BroadcastStatus status = AnnouncementRetryPolicy.finalStatus(sent, notDelivered);
        String message = error + " (gave up after " + attempts + " attempt(s))";
        int updated = repository.markFinished(broadcastId, claimToken, status.name(), message, now);
        if (updated == 0) {
            return Outcome.CLAIM_LOST;
        }
        return status == BroadcastStatus.PARTIALLY_FAILED ? Outcome.PARTIALLY_FAILED : Outcome.FAILED;
    }
}
