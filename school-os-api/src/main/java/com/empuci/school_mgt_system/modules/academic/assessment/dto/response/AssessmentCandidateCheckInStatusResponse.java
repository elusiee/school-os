package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentCandidateCheckInStatusResponse(
        UUID candidateId,
        UUID studentProfileId,
        String admissionNumber,
        String candidateName,
        String verificationStatus,
        String verificationMethod,
        OffsetDateTime checkedInAt,
        UUID checkedInBy,
        String manualReason,
        boolean assessmentTaken
) {
}
