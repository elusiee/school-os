package com.empuci.school_mgt_system.modules.forms.dto.request;

import com.empuci.school_mgt_system.modules.forms.enums.FieldType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Definition of a new field. The key and type are fixed for the life of the field. */
public record FieldCreateRequest(
        @NotBlank @Size(max = 64)
        @Pattern(regexp = "^[a-z][a-z0-9_]{0,63}$",
                message = "fieldKey must start with a lowercase letter and use only lowercase letters, digits and underscores")
        String fieldKey,
        @NotBlank @Size(max = 200) String label,
        @Size(max = 500) String helpText,
        @NotNull FieldType type,
        Boolean required,
        Boolean sensitive,
        @Min(0) @Max(10000) Integer sortOrder,
        @Min(0) @Max(5000) Integer minLength,
        @Min(1) @Max(5000) Integer maxLength,
        @DecimalMin("-1000000000000000") @DecimalMax("1000000000000000") @Digits(integer = 16, fraction = 6) BigDecimal minValue,
        @DecimalMin("-1000000000000000") @DecimalMax("1000000000000000") @Digits(integer = 16, fraction = 6) BigDecimal maxValue,
        @Size(max = 200) String pattern,
        @Size(max = 50) List<@Size(max = 100) String> options
) {
}
