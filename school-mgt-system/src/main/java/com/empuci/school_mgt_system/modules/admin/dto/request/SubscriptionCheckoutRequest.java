package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

/**
 * Admin-initiated subscription checkout. The provider is selected by code so
 * the caller can choose a different provider without code changes.
 */
public record SubscriptionCheckoutRequest(
        @NotNull UUID organizationId,
        @NotNull UUID planId,
        @Positive Integer durationMonths,
        String providerCode,
        String billingEmail
) {
}
