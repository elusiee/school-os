package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptResultStatus;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AssessmentMarkingWorkspaceResponse(
        UUID attemptId,
        UUID candidateId,
        String candidateName,
        String admissionNumber,
        AssessmentAttemptResultStatus resultStatus,
        OffsetDateTime submittedAt,
        BigDecimal totalAwarded,
        BigDecimal totalMaximum,
        List<QuestionMark> marks
) {
    public record QuestionMark(
            UUID markId,
            int questionNumber,
            UUID questionVersionId,
            JsonNode prompt,
            JsonNode options,
            JsonNode answer,
            JsonNode markingRules,
            String markingStatus,
            BigDecimal awardedMarks,
            BigDecimal maximumMarks,
            UUID reviewerId,
            OffsetDateTime reviewedAt,
            String reviewReason
    ) {}
}
