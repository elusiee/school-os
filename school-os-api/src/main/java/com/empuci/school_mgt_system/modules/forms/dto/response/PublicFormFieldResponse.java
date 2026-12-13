package com.empuci.school_mgt_system.modules.forms.dto.response;

import com.empuci.school_mgt_system.modules.forms.enums.FieldType;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PublicFormFieldResponse(
        UUID id,
        String fieldKey,
        String label,
        String helpText,
        FieldType type,
        boolean required,
        int sortOrder,
        Integer minLength,
        Integer maxLength,
        BigDecimal minValue,
        BigDecimal maxValue,
        String pattern,
        List<String> options
) {
}
