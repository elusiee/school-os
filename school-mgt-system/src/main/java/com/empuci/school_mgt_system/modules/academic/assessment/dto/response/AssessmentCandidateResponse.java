package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.util.UUID;

public record AssessmentCandidateResponse(
        UUID id,
        UUID studentProfileId,
        String admissionNumber,
        String firstName,
        String lastName,
        String source,
        Boolean included
) {
}
