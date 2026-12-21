package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentCandidateCheckInResponse(
        UUID candidateId,
        UUID sessionId,
        UUID studentProfileId,
        String admissionNumber,
        String candidateName,
        UUID checkedInBy,
        OffsetDateTime checkedInAt,
        int studentIdCardVersion
) {}
