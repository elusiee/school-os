package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record EntitlementOverrideResponse(
        UUID id,
        UUID organizationId,
        String resourceCode,
        String value,
        String reason,
        UUID actorAdminId,
        OffsetDateTime expiresAt,
        boolean active,
        OffsetDateTime createdAt
) {}
