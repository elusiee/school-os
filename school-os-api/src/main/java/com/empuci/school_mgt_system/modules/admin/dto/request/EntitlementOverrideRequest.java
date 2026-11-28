package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.UUID;

public record EntitlementOverrideRequest(
        @NotNull UUID organizationId,
        @NotBlank String resourceCode,
        @NotBlank String value,
        @NotBlank String reason,
        @NotNull OffsetDateTime expiresAt
) {}
