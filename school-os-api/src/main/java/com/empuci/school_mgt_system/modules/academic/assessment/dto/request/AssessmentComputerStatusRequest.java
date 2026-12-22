package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentComputerOperationalStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AssessmentComputerStatusRequest(
        @NotNull AssessmentComputerOperationalStatus status,
        @Size(max = 500) String reason
) {
}
