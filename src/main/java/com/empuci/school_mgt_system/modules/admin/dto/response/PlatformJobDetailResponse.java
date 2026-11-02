package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PlatformJobDetailResponse(
        UUID id,
        String jobType,
        String status,
        UUID organizationId,
        int attempts,
        int maxAttempts,
        String payload,
        String errorMessage,
        OffsetDateTime startedAt,
        OffsetDateTime completedAt,
        OffsetDateTime createdAt
) {}
