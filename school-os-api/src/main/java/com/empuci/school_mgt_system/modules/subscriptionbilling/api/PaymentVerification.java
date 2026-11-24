package com.empuci.school_mgt_system.modules.subscriptionbilling.api;

import java.math.BigDecimal;

/**
 * Provider-neutral verification result. The settlement service reconciles these
 * values against the pending payment before activating a subscription.
 */
public record PaymentVerification(
        String reference,
        String status,
        BigDecimal amount,
        String currency,
        boolean success
) {
}
