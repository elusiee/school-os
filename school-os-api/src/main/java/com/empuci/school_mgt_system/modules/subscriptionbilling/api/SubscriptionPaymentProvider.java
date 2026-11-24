package com.empuci.school_mgt_system.modules.subscriptionbilling.api;

import com.empuci.school_mgt_system.modules.admin.entity.Payment;

/**
 * Extension point for subscription payments.
 *
 * <p>Implement this interface and publish it as a Spring bean to add a provider.
 * Nothing in this package imports {@code modules.finance}; the tenant fee gateway
 * stays independent.</p>
 */
public interface SubscriptionPaymentProvider {

    /** Stable code stored on the payment row, e.g. {@code PAYSTACK} or {@code MANUAL}. */
    String code();

    /** True when this provider can be selected for new checkouts. */
    default boolean available() {
        return true;
    }

    CheckoutSession initiate(CheckoutRequest request);

    PaymentVerification verify(Payment payment);

    boolean isValidWebhookSignature(byte[] rawBody, String signature);

    /** Parse a previously signature-verified body. */
    WebhookPayload parseWebhook(byte[] rawBody);
}
