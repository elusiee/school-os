package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import tools.jackson.databind.JsonNode;

public record CmsPageUpsertRequest(
        String slug,
        String title,
        String seoTitle,
        String seoMetaDescription,
        String ogTitle,
        String ogDescription,
        String ogImage,
        String canonicalUrl,
        Boolean isIndexable,
        JsonNode blocks
) {}