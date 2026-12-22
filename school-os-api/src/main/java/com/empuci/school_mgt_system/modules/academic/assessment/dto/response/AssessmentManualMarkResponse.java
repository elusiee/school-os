package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptMarkingStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentManualMarkResponse(
        UUID markId,
        int questionNumber,
        AssessmentAttemptMarkingStatus status,
        BigDecimal awardedMarks,
        BigDecimal maximumMarks,
        UUID reviewerId,
        OffsetDateTime reviewedAt,
        String reason
) {
}
