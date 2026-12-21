package com.empuci.school_mgt_system.modules.grading.dto.request;

import java.math.BigDecimal;
import java.util.UUID;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record AssessmentConfigUpdateRequest(
        @Size(min = 1, max = 100) String name,
        @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal weightPercentage,
        @DecimalMin("0.01") @DecimalMax("1000.00") @Digits(integer = 4, fraction = 2) BigDecimal maxScore,
        @Min(0) @Max(100) Integer sequence,
        UUID termId,
        UUID subjectId,
        UUID classId,
        UUID academicSessionId,
        AssessmentDeliveryMode deliveryMode,
        AssessmentAggregationPolicy aggregationPolicy
) {}
