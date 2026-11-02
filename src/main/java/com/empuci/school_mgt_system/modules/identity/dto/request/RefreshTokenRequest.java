package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.NotBlank;

public record RefreshTokenRequest(
        @NotBlank(message = "email must not be blank")
        String refreshToken
) {
}
