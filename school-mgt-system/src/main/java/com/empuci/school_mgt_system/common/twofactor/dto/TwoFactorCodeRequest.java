package com.empuci.school_mgt_system.common.twofactor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A six-digit TOTP code or an unused recovery code. */
public record TwoFactorCodeRequest(
        @NotBlank(message = "Enter your verification code")
        @Size(max = 32, message = "Verification code is too long")
        String code
) {
}
