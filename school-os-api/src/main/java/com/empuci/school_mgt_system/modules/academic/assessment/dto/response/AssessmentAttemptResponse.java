package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentNavigationMode;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentAttemptResponse(
        UUID attemptId,
        UUID sessionId,
        UUID candidateId,
        int attemptNumber,
        int attemptsUsed,
        int maxAttempts,
        int attemptsRemaining,
        AssessmentAttemptStatus status,
        boolean isPractice,
        AssessmentNavigationMode navigationMode,
        int currentQuestionNumber,
        OffsetDateTime startedAt,
        OffsetDateTime deadlineAt,
        OffsetDateTime serverNow,
        String paperJson
) {
}
