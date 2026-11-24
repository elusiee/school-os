package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import java.util.Map;

public record UserCreateRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 72, message = "password must be between 8 and 72 characters") String password,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @Size(max = 100) String otherNames,
        @Pattern(regexp = "^[+]?[0-9 ()\\-]{7,25}$", message = "Invalid phone number") String phone,
        @Size(max = 50) String targetRole,
        @Size(max = 100) Map<String, Object> customFields
) {
}
