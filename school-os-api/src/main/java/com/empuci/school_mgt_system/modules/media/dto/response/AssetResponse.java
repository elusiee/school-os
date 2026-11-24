package com.empuci.school_mgt_system.modules.media.dto.response;

import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;

import java.time.Instant;
import java.util.UUID;

/**
 * Metadata only. The file itself is fetched with
 * GET /{schoolSlug}/api/v1/assets/{id}/content (authenticated).
 * No storage path or key is ever included.
 */
public record AssetResponse(
        UUID id,
        String name,
        String fileName,
        AssetCategory category,
        String contentType,
        long sizeBytes,
        String sha256,
        UUID branchId,
        UploaderResponse uploadedBy,
        boolean schoolLogo,
        Instant createdAt
) {}
