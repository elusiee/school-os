package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AssessmentResultCorrectionRequest(
        @NotBlank @Size(max = 2000) String reason,
        @DecimalMin("0.0") BigDecimal correctedTotalAwarded
) {}
