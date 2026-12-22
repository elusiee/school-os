package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentOperationsSummaryResponse(
        UUID sessionId,
        long candidateCount,
        long checkedInCount,
        long inProgressCount,
        long submittedCount,
        long absentCount,
        long incidentCount,
        long openIncidentCount,
        OffsetDateTime serverTime
) {
}
