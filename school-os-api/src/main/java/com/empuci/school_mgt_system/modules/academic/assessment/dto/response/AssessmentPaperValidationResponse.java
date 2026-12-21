package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ValidationIssueResponse;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record AssessmentPaperValidationResponse(
        boolean valid,
        BigDecimal calculatedTotalMarks,
        List<ValidationIssueResponse> errors,
        List<ValidationIssueResponse> warnings,
        OffsetDateTime checkedAt
) {
}
