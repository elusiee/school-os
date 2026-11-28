package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PlatformSubscriptionResponse(
        UUID id,
        UUID organizationId,
        UUID planId,
        String planName,
        String status,
        OffsetDateTime startDate,
        OffsetDateTime endDate,
        boolean autoRenew,
        String externalSubscriptionId,
        OffsetDateTime trialStartedAt,
        OffsetDateTime trialEndsAt,
        String billingArrangement,
        Integer instalmentCount
) {}
