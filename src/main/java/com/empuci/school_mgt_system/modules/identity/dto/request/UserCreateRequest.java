package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserCreateRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, message = "password must be at least 8 characters") String password,
        @NotBlank String firstName,
        @NotBlank String lastName,
        String otherNames,
        String phone,
        String targetRole
) {
}
