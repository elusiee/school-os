package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssessmentVersionCorrectionRequest(
        @NotBlank @Size(max = 2000) String reason
) {
}
