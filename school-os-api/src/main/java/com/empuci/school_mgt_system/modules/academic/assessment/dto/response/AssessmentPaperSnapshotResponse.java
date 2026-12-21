package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentPaperSnapshotResponse(
        UUID versionId,
        int versionNumber,
        String sha256,
        long candidateVariants,
        OffsetDateTime publishedAt
) {
}
