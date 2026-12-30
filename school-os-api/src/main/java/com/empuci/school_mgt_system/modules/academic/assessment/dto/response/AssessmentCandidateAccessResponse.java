package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentCandidateAccessResponse(
        UUID sessionId,
        UUID candidateId,
        OffsetDateTime expiresAt,
        boolean practiceMode
) {
    public AssessmentCandidateAccessResponse(UUID sessionId, UUID candidateId, OffsetDateTime expiresAt) {
        this(sessionId, candidateId, expiresAt, false);
    }
}
