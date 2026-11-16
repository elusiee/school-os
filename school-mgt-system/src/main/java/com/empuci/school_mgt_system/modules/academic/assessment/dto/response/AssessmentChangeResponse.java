package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentChangeResponse(
        UUID id,
        UUID versionId,
        UUID actorId,
        String actorName,
        String changeType,
        String details,
        OffsetDateTime createdAt
) {
}
