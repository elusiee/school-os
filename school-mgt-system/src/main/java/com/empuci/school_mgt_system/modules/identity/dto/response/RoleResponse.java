package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.util.Set;
import java.util.UUID;

public record RoleResponse(
        UUID id,
        UUID organizationId,
        String name,
        String description,
        boolean systemRole,
        boolean active,
        Set<String> permissionCodes
) {}
