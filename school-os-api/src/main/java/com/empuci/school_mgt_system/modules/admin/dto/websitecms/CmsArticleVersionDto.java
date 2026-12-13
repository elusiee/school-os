package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import tools.jackson.databind.JsonNode;
import java.util.UUID;

public record CmsArticleVersionDto(
        UUID id,
        Integer versionNo,
        String status,
        String title,
        String slug,
        String excerpt,
        String coverMediaKey,
        Boolean featured,
        String authorName,
        UUID authorAdminId,
        String createdAt,
        UUID createdBy,
        String promotedAt,
        String publishedAt,
        String scheduledAt,
        JsonNode blocksJson
) {}
