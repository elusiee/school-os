package com.empuci.school_mgt_system.modules.careers.onboarding.dto;

import java.util.List;

public record TemplateCategoryWithItemsResponse(
        TemplateCategoryResponse category,
        List<TemplateItemResponse> items
) {}
