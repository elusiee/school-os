package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record GateDismissalRestrictionRequest(
        @NotBlank @Size(max = 2000) String reason,
        Boolean active,
        LocalDate effectiveStartDate,
        LocalDate effectiveEndDate,
        @NotNull Map<String, Object> expression,
        @NotNull List<GatePolicyTargetRequest> targets
) {}
