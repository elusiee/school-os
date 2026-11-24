package com.empuci.school_mgt_system.common.notification.dto;

import com.empuci.school_mgt_system.common.notification.model.AnnouncementDelivery;

import java.time.Instant;
import java.util.UUID;

public record AnnouncementDeliveryResponse(
        UUID id,
        String channel,
        String recipient,
        String status,
        int attemptCount,
        String lastError,
        String provider,
        Instant sentAt
) {
    public static AnnouncementDeliveryResponse from(AnnouncementDelivery d) {
        return new AnnouncementDeliveryResponse(
                d.getId(),
                d.getChannel().name(),
                d.getRecipient(),
                d.getStatus().name(),
                d.getAttemptCount(),
                d.getLastError(),
                d.getProvider(),
                d.getSentAt()
        );
    }
}
