package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.SubscriptionCheckoutRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.SubscriptionCheckoutResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.CheckoutRequest;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.CheckoutSession;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrates checkout without knowing any provider specifics.
 */
@Service
@RequiredArgsConstructor
public class SubscriptionCheckoutService {

    public static final String METADATA_KIND = "SUBSCRIPTION";

    private final PaymentRepository paymentRepository;
    private final PlanRepository planRepository;
    private final SubscriptionPaymentProviderRegistry providerRegistry;
    private final SubscriptionBillingSettingsService settings;
    private final PlatformAuditLogService auditLogService;

    public SubscriptionCheckoutResponse checkout(SubscriptionCheckoutRequest request) {
        return checkout(request, null, null);
    }

    public SubscriptionCheckoutResponse checkout(SubscriptionCheckoutRequest request, UUID actorAdminId) {
        return checkout(request, actorAdminId, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public SubscriptionCheckoutResponse checkout(SubscriptionCheckoutRequest request, UUID actorAdminId, String callbackUrl) {
        Plan plan = planRepository.findById(request.planId())
                .orElseThrow(() -> new IllegalArgumentException("Subscription plan not found."));
        if (plan.getIsActive() == null || !plan.getIsActive()) {
            throw new IllegalArgumentException("Subscription plan is not active.");
        }

        SubscriptionPaymentProvider provider = providerRegistry.resolve(request.providerCode());
        String reference = "SUB-" + UUID.randomUUID().toString().toUpperCase();
        int months = request.durationMonths() == null || request.durationMonths() <= 0
                ? 1 : request.durationMonths();
        String arrangement = plan.getBillingArrangement() == null ? "FULL_UPFRONT" : plan.getBillingArrangement();
        boolean instalments = "MONTHLY_INSTALMENTS".equals(arrangement);
        BigDecimal amount = instalments
                ? plan.getPrice()
                : plan.getPrice().multiply(BigDecimal.valueOf(months));
        String currency = plan.getCurrency() == null || plan.getCurrency().isBlank()
                ? settings.currency() : plan.getCurrency();
        String email = request.billingEmail() == null || request.billingEmail().isBlank()
                ? "billing@schoolos.app" : request.billingEmail();

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("kind", METADATA_KIND);
        metadata.put("organizationId", request.organizationId().toString());
        metadata.put("planId", plan.getId().toString());
        metadata.put("durationMonths", months);
        metadata.put("billingArrangement", arrangement);
        metadata.put("instalmentNumber", 1);

        String effectiveCallback = callbackUrl == null || callbackUrl.isBlank()
                ? settings.callbackUrl() : callbackUrl;
        CheckoutSession session = provider.initiate(new CheckoutRequest(
                UUID.randomUUID(), reference, amount, currency, email,
                effectiveCallback, settings.returnUrl(), metadata));
        if (session.checkoutUrl() != null && !session.checkoutUrl().isBlank()) {
            metadata.put("checkoutUrl", session.checkoutUrl());
        }

        Payment payment = Payment.builder()
                .organizationId(request.organizationId())
                .amount(amount)
                .currency(currency)
                .status("PENDING")
                .provider(provider.code())
                .providerReference(session.reference() == null ? reference : session.reference())
                .metadata(metadata)
                .build();
        payment = paymentRepository.save(payment);

        // Success audit joins this transaction: if the audit write fails, the
        // payment creation is rolled back instead of committing without its audit.
        auditLogService.record(actorAdminId, request.organizationId(), null, "SUBSCRIPTION_CHECKOUT_STARTED",
                "PAYMENT", payment.getId(), "Started subscription checkout", null, null,
                Map.of("organizationId", String.valueOf(request.organizationId()),
                        "planId", String.valueOf(request.planId()),
                        "durationMonths", months), true);

        return new SubscriptionCheckoutResponse(
                payment.getId(), payment.getProviderReference(), provider.code(), "PENDING",
                session.checkoutUrl(), amount, currency);
    }
}
