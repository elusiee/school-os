package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCodeFormat;

public record AssessmentCandidateCodePolicyResponse(
        AssessmentCandidateCodeFormat format,
        int length
) {
}
