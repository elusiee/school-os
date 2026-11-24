package com.empuci.school_mgt_system.modules.subscriptionbilling.api;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Provider-neutral checkout command. No payment-provider types leak into this record.
 */
public record CheckoutRequest(
        UUID paymentId,
        String reference,
        BigDecimal amount,
        String currency,
        String email,
        String callbackUrl,
        String returnUrl,
        Map<String, Object> metadata
) {
}
