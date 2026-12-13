package com.empuci.school_mgt_system.modules.careers.onboarding.dto;

import java.util.UUID;

public record TemplateCategoryResponse(
        UUID id,
        String name,
        int sortOrder
) {}
