package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.util.UUID;

public record RoleInfo(
        UUID id,
        String name,
        String description,
        boolean systemRole
) {}
