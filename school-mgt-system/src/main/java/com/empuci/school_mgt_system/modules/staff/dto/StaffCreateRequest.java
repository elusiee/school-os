package com.empuci.school_mgt_system.modules.staff.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record StaffCreateRequest(
        @NotBlank @Email String email,
        @NotBlank String firstName,
        @NotBlank String lastName,
        String otherNames,
        String phone,
        @Size(min = 8, max = 72) String password,
        @Size(max = 100) Map<String, Object> customFields
) {}
