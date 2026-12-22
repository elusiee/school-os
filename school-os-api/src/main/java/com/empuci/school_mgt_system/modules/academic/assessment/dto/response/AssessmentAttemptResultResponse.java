package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptResultStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentAttemptResultResponse(
        UUID resultId,
        UUID attemptId,
        AssessmentAttemptResultStatus status,
        BigDecimal awardedMarks,
        BigDecimal maximumMarks,
        OffsetDateTime submittedAt,
        OffsetDateTime approvedAt,
        OffsetDateTime publishedAt
) {
}
