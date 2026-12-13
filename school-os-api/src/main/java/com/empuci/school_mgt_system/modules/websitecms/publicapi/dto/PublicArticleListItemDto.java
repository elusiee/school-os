package com.empuci.school_mgt_system.modules.websitecms.publicapi.dto;

import java.util.List;

public record PublicArticleListItemDto(
        String slug,
        String title,
        String excerpt,
        String coverMediaKey,
        String authorName,
        String publishedAt,
        Boolean featured,
        List<PublicArticleTaxonomyDto> categories,
        List<PublicArticleTaxonomyDto> tags,
        String seoTitle,
        String seoMetaDescription,
        String canonicalUrl,
        Boolean isIndexable
) {}
