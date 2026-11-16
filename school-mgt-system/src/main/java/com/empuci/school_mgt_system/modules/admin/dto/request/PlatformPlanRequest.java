package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record PlatformPlanRequest(
        @NotBlank String name,
        @NotBlank String code,
        String description,
        @NotNull @DecimalMin("0.0") BigDecimal price,
        @NotBlank String currency,
        @NotBlank String billingInterval,
        Integer maxUsers,
        Integer maxBranches,
        Integer maxStudents,
        Long storageLimitMb,
        Integer aiCredits
) {}
