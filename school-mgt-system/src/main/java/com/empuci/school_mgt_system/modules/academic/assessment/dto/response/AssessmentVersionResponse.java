package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentVersionResponse(
        UUID id,
        Integer versionNumber,
        String status,
        OffsetDateTime validatedAt,
        OffsetDateTime publishedAt,
        UUID publishedBy,
        String publishedByName,
        OffsetDateTime supersededAt,
        OffsetDateTime createdAt,
        int sessionCount
) {
}
