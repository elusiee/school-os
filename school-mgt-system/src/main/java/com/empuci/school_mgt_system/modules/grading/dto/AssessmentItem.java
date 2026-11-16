
package com.empuci.school_mgt_system.modules.grading.dto;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record AssessmentItem(
        @NotBlank(message = "Assessment name is required (e.g. Mid-Term Test)") @Size(max = 100) String name,
        @NotNull(message = "Weight percentage is required") @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal weightPercentage,
        @NotNull(message = "Max score limit is required") @DecimalMin("0.01") @DecimalMax("1000.00") @Digits(integer = 4, fraction = 2) BigDecimal maxScore,
        @NotNull(message = "Sequence order is required") @Min(0) @Max(100) Integer sequence
) {}