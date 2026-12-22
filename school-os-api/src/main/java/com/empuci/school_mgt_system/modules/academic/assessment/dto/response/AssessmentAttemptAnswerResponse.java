package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record AssessmentAttemptAnswerResponse(
        UUID attemptId,
        int questionNumber,
        UUID questionVersionId,
        Map<String, Object> answer,
        long syncVersion,
        OffsetDateTime updatedAt
) {
}
