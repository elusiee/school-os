package com.empuci.school_mgt_system.modules.forms.validation;

import com.empuci.school_mgt_system.modules.forms.enums.FieldType;

import java.math.BigDecimal;
import java.util.List;

/**
 * Immutable snapshot of one field of a school's form, used by the validation engine. It deliberately
 * has no JPA or Spring types so the engine can be tested on its own.
 */
public record FieldDefinition(
        String key,
        String label,
        FieldType type,
        boolean required,
        boolean active,
        boolean sensitive,
        Integer minLength,
        Integer maxLength,
        BigDecimal minValue,
        BigDecimal maxValue,
        String pattern,
        List<String> options,
        int sortOrder
) {
    public FieldDefinition {
        options = options == null ? List.of() : List.copyOf(options);
    }
}
