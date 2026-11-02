package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PlatformAuditLogResponse(
        UUID id,
        UUID adminId,
        String adminEmail,
        UUID organizationId,
        UUID targetUserId,
        String action,
        String resourceType,
        UUID resourceId,
        String description,
        String ipAddress,
        String userAgent,
        boolean success,
        String metadata,
        OffsetDateTime createdAt
) {}
