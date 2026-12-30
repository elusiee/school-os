package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

public record GateDismissalRestrictionPreviewRequest(
        @NotNull UUID studentProfileId,
        @NotNull Map<String, Object> expression,
        LocalDate effectiveStartDate,
        LocalDate effectiveEndDate) {}
