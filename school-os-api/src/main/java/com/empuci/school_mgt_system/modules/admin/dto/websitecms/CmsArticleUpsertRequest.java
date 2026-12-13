package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import tools.jackson.databind.JsonNode;
import java.util.List;
import java.util.UUID;

public record CmsArticleUpsertRequest(
        String slug,
        String title,
        String excerpt,
        String coverMediaKey,
        Boolean featured,
        String authorName,
        UUID authorAdminId,
        String seoTitle,
        String seoMetaDescription,
        String ogTitle,
        String ogDescription,
        String ogImage,
        String canonicalUrl,
        Boolean isIndexable,
        JsonNode blocks,
        List<UUID> categoryIds,
        List<UUID> tagIds,
        Long rowVersion
) {}
