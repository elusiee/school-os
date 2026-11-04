package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(

        @NotBlank(message = "email must not be blank")
        @NotBlank @Email(message = "email must be a valid email address")
        String email,

        @NotBlank(message = "password must not be blank")
        String password,
//        @NotBlank
        String recaptchaToken
) {
}