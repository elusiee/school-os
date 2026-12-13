package com.empuci.school_mgt_system.modules.websitecms.publicapi.dto;

import tools.jackson.databind.JsonNode;
import java.util.List;

public record PublicArticleDetailDto(
        String slug,
        String title,
        String excerpt,
        String coverMediaKey,
        String authorName,
        String publishedAt,
        String updatedAt,
        Boolean featured,
        List<PublicArticleTaxonomyDto> categories,
        List<PublicArticleTaxonomyDto> tags,
        String seoTitle,
        String seoMetaDescription,
        String canonicalUrl,
        Boolean isIndexable,
        String ogTitle,
        String ogDescription,
        String ogImage,
        JsonNode body
) {}
