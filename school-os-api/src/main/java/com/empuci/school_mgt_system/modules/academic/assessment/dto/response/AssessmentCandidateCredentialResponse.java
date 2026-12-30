package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCodeFormat;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentCandidateCredentialResponse(
        UUID leaseId,
        UUID candidateId,
        String candidateName,
        String admissionNumber,
        String oneTimeCode,
        AssessmentCandidateCodeFormat codeFormat,
        OffsetDateTime expiresAt
) {
}
