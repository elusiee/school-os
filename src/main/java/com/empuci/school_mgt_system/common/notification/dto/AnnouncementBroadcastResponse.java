package com.empuci.school_mgt_system.common.notification.dto;

import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast;

import java.time.Instant;
import java.util.UUID;

public record AnnouncementBroadcastResponse(
        UUID id,
        UUID branchId,
        UUID createdById,
        String title,
        String message,
        String channel,
        String dispatchStatus,
        String dispatchError,
        Instant createdAt,
        Instant dispatchedAt,
        Instant updatedAt,
        int attemptCount,
        Instant nextAttemptAt,
        long totalDeliveries,
        long sentDeliveries,
        long failedDeliveries,
        long pendingDeliveries,
        Instant scheduledFor
) {

    /** Per-recipient totals for one broadcast. */
    public record DeliveryCounts(long total, long sent, long failed, long pending) {
        public static final DeliveryCounts NONE = new DeliveryCounts(0, 0, 0, 0);
    }

    public static AnnouncementBroadcastResponse from(AnnouncementBroadcast broadcast) {
        return from(broadcast, DeliveryCounts.NONE);
    }

    public static AnnouncementBroadcastResponse from(
            AnnouncementBroadcast broadcast,
            DeliveryCounts counts
    ) {
        return new AnnouncementBroadcastResponse(
                broadcast.getId(),
                broadcast.getBranch() == null
                        ? null
                        : broadcast.getBranch().getId(),
                broadcast.getCreatedBy().getId(),
                broadcast.getTitle(),
                broadcast.getMessage(),
                broadcast.getChannel().name(),
                broadcast.getDispatchStatus().name(),
                broadcast.getDispatchError(),
                broadcast.getCreatedAt(),
                broadcast.getDispatchedAt(),
                broadcast.getUpdatedAt(),
                broadcast.getAttemptCount(),
                broadcast.getNextAttemptAt(),
                counts.total(),
                counts.sent(),
                counts.failed(),
                counts.pending(),
                broadcast.getScheduledFor()
        );
    }
}
