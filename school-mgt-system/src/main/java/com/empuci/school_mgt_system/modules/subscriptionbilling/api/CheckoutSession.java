package com.empuci.school_mgt_system.modules.subscriptionbilling.api;

/**
 * Result of initializing a checkout. {@code checkoutUrl} may be null for providers
 * that complete payment asynchronously (for example a manual/admin provider).
 */
public record CheckoutSession(
        String reference,
        String checkoutUrl,
        String status
) {
}
