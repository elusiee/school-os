package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import tools.jackson.databind.JsonNode;
import java.util.List;
import java.util.UUID;

public record CmsArticleDto(
        UUID id,
        String slug,
        String status,
        String title,
        String excerpt,
        String coverMediaKey,
        Boolean featured,
        String authorName,
        UUID authorAdminId,
        Boolean isIndexable,
        String seoTitle,
        String seoMetaDescription,
        String ogTitle,
        String ogDescription,
        String ogImage,
        String canonicalUrl,
        UUID currentPublishedVersionId,
        UUID currentDraftVersionId,
        UUID scheduledVersionId,
        String publishedAt,
        String scheduledAt,
        String archivedAt,
        Integer scheduleRetryGeneration,
        Integer scheduleMaxAttempts,
        Long rowVersion,
        List<CmsArticleTaxonomyDto> categories,
        List<CmsArticleTaxonomyDto> tags,
        JsonNode draftBlocks,
        JsonNode publishedBlocks
) {}
