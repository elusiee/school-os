package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import java.util.Set;
import java.util.UUID;

public record PlatformRoleUpsertRequest(
        @NotBlank String name,
        @NotBlank String code,
        String description,
        Set<UUID> permissionIds
) {}
