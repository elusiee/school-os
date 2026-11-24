package com.empuci.school_mgt_system.modules.grading.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record ScoreCreateRequest(
        @NotNull UUID studentProfileId,
        @NotNull UUID assessmentConfigId,
        @NotNull UUID classSectionId,
        @NotNull @DecimalMin("0.0") BigDecimal scoreEarned
) {}
