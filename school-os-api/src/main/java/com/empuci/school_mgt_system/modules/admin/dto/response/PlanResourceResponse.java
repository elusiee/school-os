package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.util.UUID;

public record PlanResourceResponse(
        UUID id,
        String code,
        String name,
        String type,
        String unit,
        String description,
        String defaultValue,
        boolean active,
        String assignedValue
) {
}
