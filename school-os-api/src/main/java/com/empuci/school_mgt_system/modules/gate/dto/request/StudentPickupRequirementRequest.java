package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record StudentPickupRequirementRequest(
        @NotNull Boolean required,
        @NotBlank @Size(max = 2000) String reason,
        LocalDate effectiveStartDate,
        LocalDate effectiveEndDate
) {}
