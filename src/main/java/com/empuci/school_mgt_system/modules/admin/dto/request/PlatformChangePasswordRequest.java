package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotNull;

public record PlatformChangePasswordRequest(
        @NotNull String currentPassword,
        @NotNull String newPassword
) {
}
