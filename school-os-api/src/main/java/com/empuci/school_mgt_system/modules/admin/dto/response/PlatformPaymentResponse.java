package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record PlatformPaymentResponse(
        UUID id,
        UUID organizationId,
        UUID subscriptionId,
        BigDecimal amount,
        String currency,
        String status,
        String provider,
        String providerReference,
        String paymentMethod,
        OffsetDateTime paidAt,
        Map<String, Object> metadata,
        OffsetDateTime createdAt
) {}
