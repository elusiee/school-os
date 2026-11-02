package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ForgotPasswordRequest(
        @NotNull
        String email,
        @NotBlank
        String recaptchaToken
) {}
