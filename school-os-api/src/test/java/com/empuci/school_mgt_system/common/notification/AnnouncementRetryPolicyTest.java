package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast.BroadcastStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class AnnouncementRetryPolicyTest {

    private final AnnouncementRetryPolicy policy = new AnnouncementRetryPolicy(5, 60, 3600);

    @Test
    void retriesUntilMaxAttemptsThenStops() {
        assertTrue(policy.canRetry(1));
        assertTrue(policy.canRetry(4));
        assertFalse(policy.canRetry(5));
        assertFalse(policy.canRetry(6));
    }

    @Test
    void backOffDoublesAndIsCapped() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        assertEquals(now.plusSeconds(60), policy.nextAttemptAt(1, now));
        assertEquals(now.plusSeconds(120), policy.nextAttemptAt(2, now));
        assertEquals(now.plusSeconds(240), policy.nextAttemptAt(3, now));
        assertEquals(now.plusSeconds(3600), policy.nextAttemptAt(10, now));
        assertEquals(now.plusSeconds(3600), policy.nextAttemptAt(500, now));
    }

    @Test
    void finalStatusFollowsWhatWasDelivered() {
        assertEquals(BroadcastStatus.COMPLETED, AnnouncementRetryPolicy.finalStatus(10, 0));
        assertEquals(BroadcastStatus.PARTIALLY_FAILED, AnnouncementRetryPolicy.finalStatus(7, 3));
        assertEquals(BroadcastStatus.FAILED, AnnouncementRetryPolicy.finalStatus(0, 10));
        assertEquals(BroadcastStatus.FAILED, AnnouncementRetryPolicy.finalStatus(0, 0));
    }

    @Test
    void summaryKnowsWhenEverythingWasSent() {
        assertTrue(new DeliverySummary(5, 0, 0).fullyDelivered());
        assertFalse(new DeliverySummary(5, 1, 0).fullyDelivered());
        assertFalse(new DeliverySummary(5, 0, 2).fullyDelivered());
        assertFalse(new DeliverySummary(0, 0, 0).fullyDelivered());
    }
}
