package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record AssessmentPaperSectionRequest(
        @NotNull UUID subjectId,
        UUID classId,
        @NotBlank @Size(max = 160) String title,
        @Size(max = 2000) String instructions,
        @Positive Integer timeGuidanceMinutes,
        @NotNull @Positive Integer sectionOrder,
        @Positive Integer requiredAnswerCount,
        @NotNull @Size(min = 1, max = 30) List<@Valid AssessmentPaperPoolRequest> pools
) {
}
