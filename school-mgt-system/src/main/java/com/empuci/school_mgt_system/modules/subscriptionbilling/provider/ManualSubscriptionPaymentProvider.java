package com.empuci.school_mgt_system.modules.subscriptionbilling.provider;

import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.CheckoutRequest;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.CheckoutSession;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.PaymentVerification;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Fallback provider for admin-provisioned subscriptions. It never makes a network call.
 * An admin can still activate a pending manual payment through the existing manual
 * verification endpoint, which now settles the subscription as well.
 */
@Component
public class ManualSubscriptionPaymentProvider implements SubscriptionPaymentProvider {

    public static final String CODE = "MANUAL";

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public CheckoutSession initiate(CheckoutRequest request) {
        return new CheckoutSession(request.reference(), null, "PENDING");
    }

    @Override
    public PaymentVerification verify(Payment payment) {
        // Admin verification is the confirmation; no external call is involved.
        return new PaymentVerification(
                payment.getProviderReference(),
                "SUCCESS",
                payment.getAmount(),
                payment.getCurrency(),
                true
        );
    }

    @Override
    public boolean isValidWebhookSignature(byte[] rawBody, String signature) {
        return false;
    }

    @Override
    public WebhookPayload parseWebhook(byte[] rawBody) {
        throw new UnsupportedOperationException("Manual payments do not have webhooks.");
    }
}
