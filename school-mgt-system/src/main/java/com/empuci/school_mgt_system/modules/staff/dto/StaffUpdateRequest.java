package com.empuci.school_mgt_system.modules.staff.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record StaffUpdateRequest(
        @NotBlank String firstName,
        @NotBlank String lastName,
        String otherNames,
        String phone,
        @Size(max = 100) Map<String, Object> customFields
) {}
