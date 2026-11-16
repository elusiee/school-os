package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateAssessmentRequest(
        @NotBlank @Size(max = 180) String name,
        @NotNull AssessmentType assessmentType,
        String description,
        @NotNull UUID academicSessionId,
        @NotNull UUID termId,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        List<UUID> classSectionIds
) {
}
