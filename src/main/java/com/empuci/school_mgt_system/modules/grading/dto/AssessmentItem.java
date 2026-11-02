
package com.empuci.school_mgt_system.modules.grading.dto;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AssessmentItem(
        @NotBlank(message = "Assessment name is required (e.g. Mid-Term Test)") String name,
        @NotNull(message = "Weight percentage is required") BigDecimal weightPercentage,
        @NotNull(message = "Max score limit is required") BigDecimal maxScore,
        @NotNull(message = "Sequence order is required") Integer sequence
) {}