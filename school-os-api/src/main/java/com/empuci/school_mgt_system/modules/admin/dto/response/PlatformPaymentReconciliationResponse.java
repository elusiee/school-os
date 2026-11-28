package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Investigation view for payments that are still PENDING or FAILED. */
public record PlatformPaymentReconciliationResponse(
        UUID paymentId,
        UUID organizationId,
        UUID subscriptionId,
        BigDecimal amount,
        String currency,
        String paymentStatus,
        String provider,
        String providerReference,
        String latestEventStatus,
        OffsetDateTime latestEventAt,
        String reason,
        OffsetDateTime paymentCreatedAt
) {}
