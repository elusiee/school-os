package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record EvaluationScoreItemRequest(
        @NotNull UUID criterionId,
        @NotNull BigDecimal score,
        String comment
) {}
