package com.empuci.school_mgt_system.modules.academic.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true) // Automatically applies this conversion layout whenever TermStatus is referenced
public class TermStatusConverter implements AttributeConverter<TermStatus, String> {

    @Override
    public String convertToDatabaseColumn(TermStatus attribute) {
        return attribute != null ? attribute.name() : null;
    }

    @Override
    public TermStatus convertToEntityAttribute(String dbData) {
        return dbData != null ? TermStatus.valueOf(dbData) : null;
    }
}
