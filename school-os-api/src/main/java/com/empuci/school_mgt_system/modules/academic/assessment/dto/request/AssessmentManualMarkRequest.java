package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record AssessmentManualMarkRequest(
        @Positive int questionNumber,
        @DecimalMin("0.0") BigDecimal awardedMarks,
        @NotBlank @Size(max = 500) String reason
) {
}
