package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EvaluationResponse(
        UUID id,
        UUID interviewId,
        UUID assessorUserId,
        String status,
        String overallComment,
        BigDecimal overallScoreComputed,
        String overallScoreMethod,
        Instant submittedAt,
        UUID templateVersionId,
        List<EvaluationScoreResponse> scores
) {
    public record EvaluationScoreResponse(
            UUID criterionId,
            String criterionLabel,
            int displayOrder,
            BigDecimal score,
            String comment,
            Boolean required,
            BigDecimal weight
    ) {}
}
