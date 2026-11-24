package com.empuci.school_mgt_system.common.twofactor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Reauthentication required before 2FA can be turned off. */
public record TwoFactorDisableRequest(
        @NotBlank(message = "Enter your password")
        @Size(max = 200, message = "Password is too long")
        String password,

        @NotBlank(message = "Enter your verification code")
        @Size(max = 32, message = "Verification code is too long")
        String code
) {
}
