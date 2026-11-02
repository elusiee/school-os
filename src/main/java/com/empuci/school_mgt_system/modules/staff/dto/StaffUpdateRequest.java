package com.empuci.school_mgt_system.modules.staff.dto;

import jakarta.validation.constraints.NotBlank;

public record StaffUpdateRequest(
        @NotBlank String firstName,
        @NotBlank String lastName,
        String otherNames,
        String phone
) {}
