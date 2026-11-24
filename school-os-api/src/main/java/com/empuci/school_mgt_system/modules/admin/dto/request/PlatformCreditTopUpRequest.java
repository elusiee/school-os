package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PlatformCreditTopUpRequest(
        @NotNull @Min(1) Integer credits,
        @NotBlank String reason
) {}
