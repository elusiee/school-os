package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PlatformResetPasswordRequest(
        @NotBlank @Size(max = 512)
        String token,
        @NotBlank @Size(min = 8, max = 72, message = "password must be between 8 and 72 characters")
        String newPassword
) {
}
