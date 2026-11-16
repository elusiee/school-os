package com.empuci.school_mgt_system.common.notification.dto;

import java.util.List;

public record TemplateVariableCatalogResponse(
        List<VariableDefinition> system,
        List<VariableDefinition> recipient,
        boolean customVariablesSupported
) {
    public record VariableDefinition(
            String name,
            String label,
            String description,
            String example
    ) {}
}