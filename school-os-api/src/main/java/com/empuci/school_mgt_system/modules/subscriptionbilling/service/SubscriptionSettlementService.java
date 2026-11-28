package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionInstalment;
import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionPaymentEvent;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionInstalmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionPaymentEventRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.PaymentVerification;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Turns a verified provider event into subscription state. Idempotent by
 * (provider, reference); all state changes happen in the admin transaction.
 */
@Service
@RequiredArgsConstructor
public class SubscriptionSettlementService {

    private final PaymentRepository paymentRepository;
    private final PlanRepository planRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionPaymentEventRepository eventRepository;
    private final SubscriptionInstalmentRepository instalmentRepository;
    private final SubscriptionPaymentProviderRegistry providerRegistry;
    private final PlanEntitlementService entitlementService;

    @Transactional(transactionManager = "adminTransactionManager")
    public void settle(String providerCode, WebhookPayload payload) {
        SubscriptionPaymentProvider provider = providerRegistry.resolve(providerCode);
        String reference = payload.reference();
        if (reference == null || reference.isBlank()) {
            return;
        }
        if (eventRepository.findByProviderAndProviderReference(provider.code(), reference).isPresent()) {
            return;
        }

        Payment payment = paymentRepository.findByProviderAndProviderReference(provider.code(), reference)
                .orElse(null);
        if (payment == null || !isSubscriptionPayment(payment)) {
            // Not a subscription checkout. Silently ignore cross-routed finance events.
            recordEvent(provider.code(), reference, "IGNORED", payload.raw());
            return;
        }
        if ("SUCCESS".equalsIgnoreCase(payment.getStatus())) {
            recordEvent(provider.code(), reference, "ALREADY_SETTLED", payload.raw());
            return;
        }

        boolean failedEvent = isFailure(payload);
        PaymentVerification verification = failedEvent ? null : provider.verify(payment);
        boolean verified = !failedEvent && verification != null && verification.success()
                && referencesMatch(reference, verification.reference())
                && amountsMatch(payment.getAmount(), verification.amount())
                && currenciesMatch(payment.getCurrency(), verification.currency());

        Map<String, Object> metadata = payment.getMetadata() == null
                ? new LinkedHashMap<>() : new LinkedHashMap<>(payment.getMetadata());
        metadata.put("lastWebhookEvent", payload.event());
        metadata.put("lastWebhookStatus", payload.status());

        if (!verified) {
            payment.setStatus("FAILED");
            payment.setMetadata(metadata);
            paymentRepository.save(payment);
            recordEvent(provider.code(), reference, "FAILED", payload.raw());
            return;
        }

        UUID planId = uuidValue(metadata.get("planId"));
        Plan plan = planId == null ? null : planRepository.findById(planId).orElse(null);
        if (plan == null) {
            throw new IllegalStateException("Subscription plan for payment " + reference + " no longer exists.");
        }

        int months = intValue(metadata.get("durationMonths"), 1);
        OffsetDateTime now = OffsetDateTime.now();
        expireActiveSubscriptions(payment.getOrganizationId());

        String arrangement = plan.getBillingArrangement() == null ? "FULL_UPFRONT" : plan.getBillingArrangement();
        Subscription subscription = Subscription.builder()
                .organizationId(payment.getOrganizationId())
                .plan(plan)
                .status("ACTIVE")
                .startDate(now)
                .endDate(now.plusMonths(months))
                .billingArrangement(arrangement)
                .instalmentCount("MONTHLY_INSTALMENTS".equals(arrangement) ? months : null)
                .autoRenew(true)
                .externalSubscriptionId(reference)
                .build();
        subscription = subscriptionRepository.save(subscription);
        if ("MONTHLY_INSTALMENTS".equals(arrangement) && months > 1) {
            createInstalments(subscription, plan, payment, months, now);
        }

        payment.setStatus("SUCCESS");
        payment.setSubscription(subscription);
        payment.setPaidAt(now);
        metadata.put("activatedSubscriptionId", subscription.getId().toString());
        payment.setMetadata(metadata);
        paymentRepository.save(payment);
        recordEvent(provider.code(), reference, "SUCCESS", payload.raw());
        entitlementService.evict(payment.getOrganizationId());
    }

    private void createInstalments(Subscription subscription, Plan plan, Payment payment, int months, OffsetDateTime start) {
        BigDecimal monthlyAmount = plan.getPrice();
        for (int sequence = 1; sequence <= months; sequence++) {
            boolean paid = sequence == 1;
            instalmentRepository.save(SubscriptionInstalment.builder()
                    .subscription(subscription)
                    .sequence(sequence)
                    .dueDate(start.plusMonths(sequence - 1L))
                    .amount(monthlyAmount)
                    .currency(payment.getCurrency())
                    .status(paid ? "PAID" : "PENDING")
                    .paidAt(paid ? start : null)
                    .build());
        }
    }

    private void expireActiveSubscriptions(UUID organizationId) {
        List<Subscription> existing = subscriptionRepository.findByOrganizationId(organizationId);
        existing.stream()
                .filter(subscription -> "ACTIVE".equalsIgnoreCase(subscription.getStatus()))
                .forEach(subscription -> {
                    subscription.setStatus("EXPIRED");
                    subscription.setEndDate(OffsetDateTime.now());
                });
        subscriptionRepository.saveAll(existing);
    }

    private void recordEvent(String provider, String reference, String status, Map<String, Object> payload) {
        SubscriptionPaymentEvent event = SubscriptionPaymentEvent.builder()
                .provider(provider)
                .providerReference(reference)
                .status(status)
                .payload(payload)
                .processedAt(OffsetDateTime.now())
                .build();
        eventRepository.save(event);
    }

    private boolean isSubscriptionPayment(Payment payment) {
        return payment.getMetadata() != null
                && "SUBSCRIPTION".equalsIgnoreCase(String.valueOf(payment.getMetadata().get("kind")));
    }

    private boolean isFailure(WebhookPayload payload) {
        String event = payload.event() == null ? "" : payload.event().toLowerCase();
        String status = payload.status() == null ? "" : payload.status().toLowerCase();
        return event.contains("failed") || status.contains("failed")
                || "cancelled".equals(status) || "abandoned".equals(status);
    }

    private boolean referencesMatch(String expected, String actual) {
        return actual == null || expected.equalsIgnoreCase(actual);
    }

    private boolean amountsMatch(BigDecimal expected, BigDecimal actual) {
        return actual != null && expected.setScale(2).compareTo(actual.setScale(2)) == 0;
    }

    private boolean currenciesMatch(String expected, String actual) {
        return actual == null || expected.equalsIgnoreCase(actual);
    }

    private UUID uuidValue(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value.toString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private int intValue(Object value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
