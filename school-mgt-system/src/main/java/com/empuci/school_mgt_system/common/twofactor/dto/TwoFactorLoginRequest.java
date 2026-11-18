package com.empuci.school_mgt_system.common.twofactor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Second step of a password login when the account has 2FA enabled. */
public record TwoFactorLoginRequest(
        @NotBlank(message = "Challenge token is required")
        @Size(max = 512, message = "Challenge token is too long")
        String challengeToken,

        @NotBlank(message = "Enter your verification code")
        @Size(max = 32, message = "Verification code is too long")
        String code
) {
}
