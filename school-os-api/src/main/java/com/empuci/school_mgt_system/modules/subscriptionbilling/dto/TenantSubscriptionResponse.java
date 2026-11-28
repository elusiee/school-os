package com.empuci.school_mgt_system.modules.subscriptionbilling.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TenantSubscriptionResponse(
        UUID id,
        String status,
        UUID planId,
        String planName,
        String planCode,
        OffsetDateTime startDate,
        OffsetDateTime endDate,
        boolean active,
        OffsetDateTime trialStartedAt,
        OffsetDateTime trialEndsAt
) {
}
