package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.PaymentVerification;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Fallback settlement for payments where the browser returns from the provider
 * but the webhook was missed. The provider (not the browser) decides whether
 * the payment was really paid; an unverified payment stays PENDING for the webhook.
 *
 * <p>This is deliberately not a public endpoint: callers must supply the
 * organization they are authenticated for, or {@code null} for a platform admin.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionCallbackVerificationService {

    public enum Result { NOT_FOUND, PENDING, SETTLED }

    private final PaymentRepository paymentRepository;
    private final SubscriptionPaymentProviderRegistry providerRegistry;
    private final SubscriptionSettlementService settlementService;
    private final SubscriptionBillingSettingsService settings;
    private final PlatformAuditLogService auditLogService;

    public Result verify(UUID expectedOrganizationId, String reference) {
        return verify(expectedOrganizationId, reference, null);
    }

    public Result verify(UUID expectedOrganizationId, String reference, UUID actorAdminId) {
        Result result = verifyInternal(expectedOrganizationId, reference);
        if (actorAdminId != null) {
            auditLogService.record(actorAdminId, null, null, "PAYMENT_CALLBACK_VERIFIED", "PAYMENT", null,
                    "Subscription callback verification for " + reference, null, null,
                    Map.of("reference", reference == null ? "" : reference, "result", result.name()),
                    result == Result.SETTLED);
        }
        return result;
    }

    private Result verifyInternal(UUID expectedOrganizationId, String reference) {
        if (reference == null || reference.isBlank()) {
            return Result.NOT_FOUND;
        }
        Payment payment = paymentRepository.findByProviderReference(reference).orElse(null);
        if (payment == null || !isSubscriptionPayment(payment)) {
            return Result.NOT_FOUND;
        }
        // A school caller may only settle its own payment. Null means platform admin.
        if (expectedOrganizationId != null && !expectedOrganizationId.equals(payment.getOrganizationId())) {
            return Result.NOT_FOUND;
        }
        if ("SUCCESS".equalsIgnoreCase(payment.getStatus())) {
            return Result.SETTLED;
        }

        String providerCode = payment.getProvider() == null || payment.getProvider().isBlank()
                ? settings.defaultProvider() : payment.getProvider();
        try {
            SubscriptionPaymentProvider provider = providerRegistry.resolve(providerCode);
            if (!provider.available()) {
                return Result.PENDING;
            }
            PaymentVerification verification = provider.verify(payment);
            if (!matches(payment, reference, verification)) {
                // Not settled yet at the provider. Leave it to the webhook; never
                // mark it FAILED just because verification was early.
                return Result.PENDING;
            }
            try {
                settlementService.settle(provider.code(),
                        new WebhookPayload("callback.verify", reference, "success", Map.of()));
            } catch (DataIntegrityViolationException duplicate) {
                // The webhook settled the same reference first. The unique ledger
                // constraint keeps this from creating a second subscription.
                log.debug("Callback settlement lost race to webhook for {}", reference);
            }
            return Result.SETTLED;
        } catch (RuntimeException ex) {
            log.warn("Callback verification could not complete for {}: {}", reference, ex.getMessage());
            return Result.PENDING;
        }
    }

    private boolean isSubscriptionPayment(Payment payment) {
        return payment.getMetadata() != null
                && "SUBSCRIPTION".equalsIgnoreCase(String.valueOf(payment.getMetadata().get("kind")));
    }

    private boolean matches(Payment payment, String reference, PaymentVerification verification) {
        if (verification == null || !verification.success()) {
            return false;
        }
        if (verification.reference() != null && !reference.equalsIgnoreCase(verification.reference())) {
            return false;
        }
        if (verification.amount() == null) {
            return false;
        }
        BigDecimal expected = payment.getAmount() == null ? BigDecimal.ZERO : payment.getAmount();
        if (expected.setScale(2).compareTo(verification.amount().setScale(2)) != 0) {
            return false;
        }
        return verification.currency() == null
                || verification.currency().equalsIgnoreCase(payment.getCurrency());
    }
}
