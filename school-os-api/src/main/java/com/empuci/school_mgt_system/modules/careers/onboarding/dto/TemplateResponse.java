package com.empuci.school_mgt_system.modules.careers.onboarding.dto;

import java.time.Instant;
import java.util.UUID;

public record TemplateResponse(
        UUID id,
        UUID organizationId,
        String name,
        boolean archived,
        Instant createdAt,
        Instant updatedAt
) {}
