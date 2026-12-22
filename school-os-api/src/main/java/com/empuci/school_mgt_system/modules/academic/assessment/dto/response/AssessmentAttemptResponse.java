package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentAttemptResponse(
        UUID attemptId,
        UUID sessionId,
        UUID candidateId,
        short attemptNumber,
        AssessmentAttemptStatus status,
        OffsetDateTime startedAt,
        OffsetDateTime deadlineAt,
        OffsetDateTime serverNow,
        String paperJson
) {
}
