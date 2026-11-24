package com.empuci.school_mgt_system.modules.subscriptionbilling.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

/** Self-serve checkout request from a school user. Organization comes from the JWT. */
public record TenantCheckoutRequest(
        @NotNull UUID planId,
        @Positive Integer durationMonths,
        String providerCode,
        String billingEmail
) {
}
