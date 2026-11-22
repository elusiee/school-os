package com.empuci.school_mgt_system.modules.admin.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.empuci.school_mgt_system.modules.admin.entity.AdminNotificationEntity;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminNotificationResponse(
        UUID id,
        String title,
        String message,
        @JsonProperty("isRead") boolean isRead,
        String audienceScope,
        OffsetDateTime createdAt
) {
    public static AdminNotificationResponse from(AdminNotificationEntity entity) {
        return new AdminNotificationResponse(
                entity.getId(),
                entity.getTitle(),
                entity.getMessage(),
                Boolean.TRUE.equals(entity.getIsRead()),
                entity.getAudienceScope(),
                entity.getCreatedAt()
        );
    }
}
