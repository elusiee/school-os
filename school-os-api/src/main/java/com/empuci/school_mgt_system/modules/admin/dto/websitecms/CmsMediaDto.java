package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import java.util.UUID;

public record CmsMediaDto(
        UUID id,
        String storageKey,
        String originalFilename,
        String contentType,
        Long sizeBytes,
        String sha256,
        String altText,
        String caption,
        UUID uploadedBy,
        Boolean isPublished,
        String createdAt,
        String contentUrl
) {}