package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record EvaluationCriterionDto(
        UUID id,
        String label,
        String description,
        int displayOrder,
        boolean required,
        BigDecimal weight
) {}
