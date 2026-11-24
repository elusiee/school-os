package com.empuci.school_mgt_system.modules.subscriptionbilling.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TenantPaymentResponse(
        UUID id,
        String reference,
        String provider,
        String status,
        BigDecimal amount,
        String currency,
        String checkoutUrl,
        OffsetDateTime createdAt,
        OffsetDateTime paidAt
) {
}
