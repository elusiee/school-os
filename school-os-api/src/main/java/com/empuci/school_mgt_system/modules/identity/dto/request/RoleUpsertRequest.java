package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import java.util.Set;

public record RoleUpsertRequest(
        @NotBlank String name,
        String description,
        Set<String> permissionCodes
) {}
