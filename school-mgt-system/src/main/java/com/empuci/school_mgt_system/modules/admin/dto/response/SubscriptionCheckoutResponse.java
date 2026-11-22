package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record SubscriptionCheckoutResponse(
        UUID paymentId,
        String reference,
        String provider,
        String status,
        String checkoutUrl,
        BigDecimal amount,
        String currency
) {
}
