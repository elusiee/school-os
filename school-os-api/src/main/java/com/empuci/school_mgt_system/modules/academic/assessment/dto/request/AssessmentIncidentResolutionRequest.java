package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentIncidentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AssessmentIncidentResolutionRequest(
        @NotNull AssessmentIncidentStatus status,
        @NotBlank @Size(max = 5000) String outcome
) {
}
