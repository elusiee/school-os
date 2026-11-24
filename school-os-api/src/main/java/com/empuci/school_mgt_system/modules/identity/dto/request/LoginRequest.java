package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(

        @NotBlank(message = "email must not be blank")
        @NotBlank @Email(message = "email must be a valid email address")
        @Size(max = 254)
        String email,

        @NotBlank(message = "password must not be blank")
        @Size(max = 128)
        String password,
//        @NotBlank
        @Size(max = 4096)
        String recaptchaToken
) {
}