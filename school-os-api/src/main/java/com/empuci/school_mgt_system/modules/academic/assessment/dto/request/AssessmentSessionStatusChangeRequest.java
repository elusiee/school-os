package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

public record AssessmentSessionStatusChangeRequest(
        @NotNull AssessmentSessionStatus status,
        @NotNull LocalDate assessmentDate,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotBlank @Size(max = 2000) String reason
) {
}
