package com.empuci.school_mgt_system.modules.forms.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Full replacement of a field's editable settings. Key and type cannot be changed. */
public record FieldUpdateRequest(
        @NotBlank @Size(max = 200) String label,
        @Size(max = 500) String helpText,
        @NotNull Boolean required,
        @NotNull Boolean sensitive,
        @Min(0) @Max(5000) Integer minLength,
        @Min(1) @Max(5000) Integer maxLength,
        @DecimalMin("-1000000000000000") @DecimalMax("1000000000000000") @Digits(integer = 16, fraction = 6) BigDecimal minValue,
        @DecimalMin("-1000000000000000") @DecimalMax("1000000000000000") @Digits(integer = 16, fraction = 6) BigDecimal maxValue,
        @Size(max = 200) String pattern,
        @Size(max = 50) List<@Size(max = 100) String> options
) {
}
