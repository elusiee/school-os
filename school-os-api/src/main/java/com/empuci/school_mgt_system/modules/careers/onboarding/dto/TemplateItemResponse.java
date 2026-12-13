package com.empuci.school_mgt_system.modules.careers.onboarding.dto;

import java.util.UUID;

public record TemplateItemResponse(
        UUID id,
        String title,
        String description,
        boolean required,
        int sortOrder,
        boolean archived
) {}
