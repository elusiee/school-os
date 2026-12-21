package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSelectionStrategy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record AssessmentPaperPoolRequest(
        @NotBlank @Size(max = 160) String label,
        @NotNull @Positive Integer poolOrder,
        @NotNull AssessmentPaperSelectionStrategy selectionStrategy,
        @NotNull @Positive Integer selectionCount,
        @Valid AssessmentPaperBlueprintRequest blueprint,
        @Size(max = 100) List<@NotNull UUID> questionVersionIds,
        boolean shuffleQuestions,
        boolean shuffleOptions
) {
}
