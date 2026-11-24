package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Response projection for platform permissions.
 * The inverse roles collection is intentionally omitted to keep the RBAC graph
 * from being serialized recursively.
 */
public record PlatformPermissionResponse(
        UUID id,
        String code,
        String description,
        OffsetDateTime createdAt
) {}
