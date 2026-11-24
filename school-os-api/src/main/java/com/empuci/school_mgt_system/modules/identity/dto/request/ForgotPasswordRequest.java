package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ForgotPasswordRequest(
        @NotBlank @Email @Size(max = 254)
        String email,
        @NotBlank @Size(max = 4096)
        String recaptchaToken
) {}
