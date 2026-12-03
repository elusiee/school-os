package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

public record PlatformAdminSummaryResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String status,
        java.time.Instant lastLoginAt,
        Set<String> roleCodes,
        OffsetDateTime createdAt,
        boolean twoFactorEnabled
) {}
