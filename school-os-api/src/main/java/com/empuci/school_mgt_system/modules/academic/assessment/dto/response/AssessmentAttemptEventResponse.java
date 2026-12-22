package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record AssessmentAttemptEventResponse(
        UUID id,
        UUID attemptId,
        String eventType,
        Map<String, Object> details,
        OffsetDateTime occurredAt
) {
}
