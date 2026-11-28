package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionInstalment;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionInstalmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.config.SubscriptionBillingProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

/** Expires lapsed subscriptions and marks missed instalments. Safe to run repeatedly. */
@Service
@RequiredArgsConstructor
public class SubscriptionExpiryScheduler {

    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionInstalmentRepository instalmentRepository;
    private final PlanEntitlementService entitlementService;
    private final SubscriptionBillingProperties properties;

    @Scheduled(cron = "${app.subscription-billing.expiry-cron:0 0 * * * *}")
    @Transactional(transactionManager = "adminTransactionManager")
    public void expireSubscriptions() {
        if (!properties.expiryEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now();
        List<Subscription> expired = subscriptionRepository.findAll().stream()
                .filter(subscription -> "ACTIVE".equalsIgnoreCase(subscription.getStatus())
                        || "TRIAL".equalsIgnoreCase(subscription.getStatus()))
                .filter(subscription -> isExpired(subscription, now))
                .toList();
        for (Subscription subscription : expired) {
            subscription.setStatus("EXPIRED");
            subscription.setEndDate(now);
            entitlementService.evict(subscription.getOrganizationId());
        }
        subscriptionRepository.saveAll(expired);

        markOverdueInstalments(now);
    }

    private boolean isExpired(Subscription subscription, OffsetDateTime now) {
        if ("TRIAL".equalsIgnoreCase(subscription.getStatus())
                && subscription.getTrialEndsAt() != null) {
            return subscription.getTrialEndsAt().isBefore(now);
        }
        return subscription.getEndDate() != null && subscription.getEndDate().isBefore(now);
    }

    private void markOverdueInstalments(OffsetDateTime now) {
        List<SubscriptionInstalment> overdue = instalmentRepository
                .findByStatusAndDueDateBefore("PENDING", now);
        for (SubscriptionInstalment instalment : overdue) {
            instalment.setStatus("FAILED");
            Subscription subscription = instalment.getSubscription();
            if (subscription != null && "ACTIVE".equalsIgnoreCase(subscription.getStatus())) {
                subscription.setStatus("PAST_DUE");
                entitlementService.evict(subscription.getOrganizationId());
            }
        }
        instalmentRepository.saveAll(overdue);
    }
}
