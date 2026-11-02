package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PlatformFeatureFlagResponse(
        UUID id,
        String featureKey,
        String description,
        boolean enabled,
        int rolloutPercentage,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {}
