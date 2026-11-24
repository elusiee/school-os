package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.dto.TemplateVariableCatalogResponse;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class TemplateVariableCatalog {

    public TemplateVariableCatalogResponse getCatalog() {
        return new TemplateVariableCatalogResponse(
                List.of(
                        new TemplateVariableCatalogResponse.VariableDefinition(
                                "school_name",
                                "School name",
                                "Name of the current organization",
                                "Greenfield Academy"
                        ),
                        new TemplateVariableCatalogResponse.VariableDefinition(
                                "school_address",
                                "School address",
                                "Address of the current organization",
                                "Asaba, Delta State"
                        ),
                        new TemplateVariableCatalogResponse.VariableDefinition(
                                "branch_name",
                                "Branch name",
                                "Name of the active branch; empty when no branch is active",
                                "Asaba Campus"
                        ),
                        new TemplateVariableCatalogResponse.VariableDefinition(
                                "current_date",
                                "Current date",
                                "Current application date in ISO format",
                                "2026-10-22"
                        )
                ),
                List.of(),
                true
        );
    }
}