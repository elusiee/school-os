package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ParentPickupPreferenceRequest(
        UUID operationId,
        @NotNull Boolean enabled,
        @NotEmpty List<UUID> studentIds,
        @NotBlank @Size(max = 2000) String reason,
        LocalDate effectiveStartDate,
        LocalDate effectiveEndDate,
        @NotNull Map<String, Object> expression
) {}
