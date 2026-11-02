package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;

public record PlatformRefreshTokenRequest(
        @NotBlank(message = "email must not be blank")
        String refreshToken
) {
}
