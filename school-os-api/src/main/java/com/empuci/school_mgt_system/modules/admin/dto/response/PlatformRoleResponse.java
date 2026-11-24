package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Response projection for platform roles.
 *
 * The cyclic RBAC graph (admins, permissions) is deliberately not exposed.
 * Callers that need the full permission set use the dedicated
 * /admin/roles/{roleId}/permissions endpoint; here a count is enough.
 */
public record PlatformRoleResponse(
        UUID id,
        String name,
        String code,
        String description,
        Boolean isSystemRole,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        long permissionCount
) {}
