package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperBuildMode;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentNavigationMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record AssessmentPaperRequest(
        @NotNull AssessmentPaperBuildMode buildMode,
        UUID templateId,
        @Size(max = 4000) String instructions,
        @NotNull @Positive Integer durationMinutes,
        @Positive Integer maxAttempts,
        AssessmentNavigationMode navigationMode,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal totalMarks,
        @NotNull @Size(min = 1, max = 30) List<@Valid AssessmentPaperSectionRequest> sections
) {
}
