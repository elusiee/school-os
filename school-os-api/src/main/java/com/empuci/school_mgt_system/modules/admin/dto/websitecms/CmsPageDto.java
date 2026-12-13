package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record CmsPageDto(
        String slug,
        String title,
        String status,
        String seoTitle,
        String seoMetaDescription,
        String ogTitle,
        String ogDescription,
        String ogImage,
        String canonicalUrl,
        Boolean isIndexable,
        UUID currentPublishedVersionId,
        UUID currentDraftVersionId,
        String publishedAt,
        String updatedAt,
        UUID updatedBy,
        JsonNode publishedBlocks,
        JsonNode draftBlocks
) {}