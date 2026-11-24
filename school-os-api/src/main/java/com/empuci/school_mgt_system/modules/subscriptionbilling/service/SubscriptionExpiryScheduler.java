package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.config.SubscriptionBillingProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

/** Expires ACTIVE subscriptions whose endDate has passed. Safe to run repeatedly. */
@Service
@RequiredArgsConstructor
public class SubscriptionExpiryScheduler {

    private final SubscriptionRepository subscriptionRepository;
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
                .filter(subscription -> "ACTIVE".equalsIgnoreCase(subscription.getStatus()))
                .filter(subscription -> subscription.getEndDate() != null
                        && subscription.getEndDate().isBefore(now))
                .toList();
        for (Subscription subscription : expired) {
            subscription.setStatus("EXPIRED");
            subscription.setEndDate(now);
            entitlementService.evict(subscription.getOrganizationId());
        }
        subscriptionRepository.saveAll(expired);
    }
}
