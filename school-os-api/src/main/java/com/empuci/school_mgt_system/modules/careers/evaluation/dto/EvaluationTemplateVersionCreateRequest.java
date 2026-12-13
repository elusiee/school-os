package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record EvaluationTemplateVersionCreateRequest(
        @NotNull Integer scoringScaleMin,
        @NotNull Integer scoringScaleMax,
        @NotEmpty @Valid List<CriterionItem> criteria
) {
    public record CriterionItem(
            @NotBlank String label,
            String description,
            boolean required,
            java.math.BigDecimal weight
    ) {}
}
