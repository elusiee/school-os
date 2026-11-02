package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.util.List;
import java.util.UUID;

public record AdminRoleInfo(
        UUID id,
        String name,
        String code,
        String description,
        boolean isSystemRole
) {
}
