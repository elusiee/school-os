package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * NOTE: isActive is retained for constructor compatibility but is IGNORED by UserService.
 * Use POST /users/{id}/disable or /enable (USER_DISABLE permission) to change activation.
 */
public record UserUpdateRequest(
        @Size(max = 100) String firstName,
        @Size(max = 100) String lastName,
        @Size(max = 100) String otherNames,
        @Pattern(regexp = "^[+]?[0-9 ()\\-]{7,25}$", message = "Invalid phone number")
        String phone,
        @Email @Size(max = 254) String email,
        Boolean isActive,
        @Size(max = 100) Map<String, Object> customFields
) {}
