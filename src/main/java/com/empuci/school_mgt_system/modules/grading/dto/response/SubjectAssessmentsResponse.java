package com.empuci.school_mgt_system.modules.grading.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record SubjectAssessmentsResponse(
        UUID classSectionId,
        UUID subjectId,
        UUID termId,
        boolean termActive,
        int unconfirmedCount,
        List<AssessmentItemResponse> assessments
) {
    public record AssessmentItemResponse(
            UUID id,
            String name,
            BigDecimal maxScore,
            BigDecimal weightPercentage,
            Integer sequence
    ) {}
}
