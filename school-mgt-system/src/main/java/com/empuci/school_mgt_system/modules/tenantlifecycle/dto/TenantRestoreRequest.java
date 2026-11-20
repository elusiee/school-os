package com.empuci.school_mgt_system.modules.tenantlifecycle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TenantRestoreRequest(
        @NotBlank @Size(max = 120) String confirmSlug,
        @NotBlank String password,
        String code
) {
}
