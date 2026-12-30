package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCodeFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AssessmentCandidateCodePolicyRequest(
        @NotNull AssessmentCandidateCodeFormat format,
        @Min(6) @Max(12) int length
) {
}
