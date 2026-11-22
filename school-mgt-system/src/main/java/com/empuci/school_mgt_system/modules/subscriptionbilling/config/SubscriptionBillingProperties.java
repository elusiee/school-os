package com.empuci.school_mgt_system.modules.subscriptionbilling.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration for subscription billing. Keys are deliberately separate from
 * the tenant fee gateway so a different provider can be selected later without
 * touching finance code.
 */
@ConfigurationProperties("app.subscription-billing")
public record SubscriptionBillingProperties(
        @DefaultValue("MANUAL") String defaultProvider,
        @DefaultValue("NGN") String currency,
        @DefaultValue("true") boolean enforcePlanResources,
        @DefaultValue("true") boolean expiryEnabled,
        @DefaultValue("0 0 * * * *") String expiryCron,
        @DefaultValue("") String paystackSecretKey,
        @DefaultValue("") String paystackWebhookSecret,
        @DefaultValue("https://api.paystack.co/transaction/initialize") String paystackInitializeUrl,
        @DefaultValue("https://api.paystack.co/transaction/verify/") String paystackVerifyUrl,
        @DefaultValue("") String callbackUrl,
        @DefaultValue("") String returnUrl
) {
}
