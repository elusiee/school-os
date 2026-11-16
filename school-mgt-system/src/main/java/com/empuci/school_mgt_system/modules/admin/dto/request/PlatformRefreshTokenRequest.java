package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PlatformRefreshTokenRequest(
        @NotBlank(message = "refreshToken must not be blank")
        @Size(max = 2048, message = "refreshToken is too long")
        String refreshToken
) {
}
