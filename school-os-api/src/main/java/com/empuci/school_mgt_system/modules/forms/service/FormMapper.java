package com.empuci.school_mgt_system.modules.forms.service;

import com.empuci.school_mgt_system.modules.forms.dto.response.FieldResponse;
import com.empuci.school_mgt_system.modules.forms.dto.response.FormResponse;
import com.empuci.school_mgt_system.modules.forms.dto.response.FormRoleSummaryResponse;
import com.empuci.school_mgt_system.modules.forms.dto.response.FormSummaryResponse;
import com.empuci.school_mgt_system.modules.forms.entity.CustomForm;
import com.empuci.school_mgt_system.modules.forms.entity.CustomFormField;
import com.empuci.school_mgt_system.modules.forms.enums.FormAccessMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormAudienceMode;
import com.empuci.school_mgt_system.modules.forms.validation.FieldDefinition;

import java.util.List;

/** Entity to DTO / validation-snapshot conversions. Entities never leave the service layer. */
final class FormMapper {

    private FormMapper() {
    }

    static FieldDefinition toDefinition(CustomFormField f) {
        return new FieldDefinition(f.getFieldKey(), f.getLabel(), f.getFieldType(), f.isRequired(), f.isActive(),
                f.isSensitive(), f.getMinLength(), f.getMaxLength(), f.getMinValue(), f.getMaxValue(),
                f.getPattern(), f.getOptions(), f.getSortOrder());
    }

    static FieldResponse toFieldResponse(CustomFormField f) {
        return new FieldResponse(f.getId(), f.getFieldKey(), f.getLabel(), f.getHelpText(), f.getFieldType(),
                f.isRequired(), f.isActive(), f.isSensitive(), f.getSortOrder(), f.getMinLength(),
                f.getMaxLength(), f.getMinValue(), f.getMaxValue(), f.getPattern(),
                f.getOptions() == null ? null : List.copyOf(f.getOptions()));
    }

    static FormResponse toFormResponse(CustomForm form, List<CustomFormField> fields,
                                       List<FormRoleSummaryResponse> targetRoles) {
        List<FormRoleSummaryResponse> roles = targetRoles == null ? List.of() : List.copyOf(targetRoles);
        return new FormResponse(
                form.getId(),
                form.getPurpose(),
                form.getSlug(),
                form.getTitle(),
                form.getDescription(),
                form.getStatus(),
                form.getAccessMode() != null ? form.getAccessMode() : FormAccessMode.PRIVATE,
                form.getAudienceMode() != null ? form.getAudienceMode() : FormAudienceMode.ALL,
                roles,
                form.getSchemaVersion(),
                form.isAllowMultipleSubmissions(),
                form.getOpensAt(),
                form.getClosesAt(),
                form.getCreatedAt(),
                form.getUpdatedAt(),
                fields.stream().map(FormMapper::toFieldResponse).toList());
    }

    static FormSummaryResponse toSummary(CustomForm form, List<FormRoleSummaryResponse> targetRoles) {
        List<FormRoleSummaryResponse> roles = targetRoles == null ? List.of() : List.copyOf(targetRoles);
        return new FormSummaryResponse(
                form.getId(),
                form.getPurpose(),
                form.getSlug(),
                form.getTitle(),
                form.getDescription(),
                form.getStatus(),
                form.getAccessMode() != null ? form.getAccessMode() : FormAccessMode.PRIVATE,
                form.getAudienceMode() != null ? form.getAudienceMode() : FormAudienceMode.ALL,
                roles,
                form.getSchemaVersion(),
                form.getOpensAt(),
                form.getClosesAt());
    }
}
