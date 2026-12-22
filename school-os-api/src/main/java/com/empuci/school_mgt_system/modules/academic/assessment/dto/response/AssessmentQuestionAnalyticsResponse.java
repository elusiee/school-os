package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.math.BigDecimal;

public record AssessmentQuestionAnalyticsResponse(
        int questionNumber,
        long candidateCount,
        long autoMarkedCount,
        long manualReviewCount,
        BigDecimal averageAwarded,
        BigDecimal averageMaximum,
        BigDecimal percentageCorrect
) {
}
