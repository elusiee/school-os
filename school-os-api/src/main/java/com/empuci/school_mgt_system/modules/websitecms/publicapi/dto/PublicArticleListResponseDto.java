package com.empuci.school_mgt_system.modules.websitecms.publicapi.dto;

import java.util.List;

public record PublicArticleListResponseDto(
        List<PublicArticleListItemDto> items,
        long total,
        int page,
        int size,
        int totalPages
) {}
