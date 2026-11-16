package com.empuci.school_mgt_system.common.notification.dto;
import java.time.Instant;
import java.util.UUID;
public record NotificationResponse(UUID id, UUID branchId, UUID targetUserId, String targetRole,
                                   String title, String message, boolean read, Instant createdAt) {}
