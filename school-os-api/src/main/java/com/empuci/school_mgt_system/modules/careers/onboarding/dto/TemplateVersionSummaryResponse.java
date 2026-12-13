package com.empuci.school_mgt_system.modules.careers.onboarding.dto;

import java.time.Instant;
import java.util.UUID;

public record TemplateVersionSummaryResponse(
        UUID id,
        int versionNumber,
        String status,
        Instant createdAt,
        Instant publishedAt
) {}
