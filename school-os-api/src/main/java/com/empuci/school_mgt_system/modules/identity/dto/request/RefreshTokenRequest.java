package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshTokenRequest(
        @NotBlank(message = "refreshToken must not be blank")
        @Size(max = 2048, message = "refreshToken is too long")
        String refreshToken
) {
}
