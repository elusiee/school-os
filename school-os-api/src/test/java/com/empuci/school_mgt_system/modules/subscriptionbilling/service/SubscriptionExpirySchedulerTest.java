package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionInstalment;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionInstalmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.config.SubscriptionBillingProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubscriptionExpirySchedulerTest {

    private static final UUID ORG = UUID.randomUUID();

    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private SubscriptionInstalmentRepository instalmentRepository;
    @Mock private PlanEntitlementService entitlementService;
    @Mock private SubscriptionBillingProperties properties;

    private SubscriptionExpiryScheduler scheduler;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(properties.expiryEnabled()).thenReturn(true);
        scheduler = new SubscriptionExpiryScheduler(
                subscriptionRepository, instalmentRepository, entitlementService, properties);
    }

    @Test
    void expiresTrialWhenTrialEndHasPassed() {
        Subscription trial = Subscription.builder()
                .organizationId(ORG)
                .plan(Plan.builder().id(UUID.randomUUID()).build())
                .status("TRIAL")
                .startDate(OffsetDateTime.now().minusDays(31))
                .endDate(OffsetDateTime.now().plusDays(30))
                .trialStartedAt(OffsetDateTime.now().minusDays(31))
                .trialEndsAt(OffsetDateTime.now().minusDays(1))
                .build();
        when(subscriptionRepository.findAll()).thenReturn(List.of(trial));
        when(instalmentRepository.findByStatusAndDueDateBefore(anyString(), any())).thenReturn(List.of());

        scheduler.expireSubscriptions();

        assertEquals("EXPIRED", trial.getStatus());
        verify(entitlementService).evict(ORG);
    }

    @Test
    void missedInstalmentMovesSubscriptionToPastDue() {
        Subscription subscription = Subscription.builder()
                .organizationId(ORG)
                .plan(Plan.builder().id(UUID.randomUUID()).build())
                .status("ACTIVE")
                .startDate(OffsetDateTime.now().minusMonths(2))
                .endDate(OffsetDateTime.now().plusMonths(10))
                .billingArrangement("MONTHLY_INSTALMENTS")
                .build();
        SubscriptionInstalment instalment = SubscriptionInstalment.builder()
                .subscription(subscription)
                .sequence(2)
                .dueDate(OffsetDateTime.now().minusDays(1))
                .amount(BigDecimal.TEN)
                .currency("NGN")
                .status("PENDING")
                .build();
        when(subscriptionRepository.findAll()).thenReturn(List.of(subscription));
        when(instalmentRepository.findByStatusAndDueDateBefore(anyString(), any())).thenReturn(List.of(instalment));

        scheduler.expireSubscriptions();

        assertEquals("FAILED", instalment.getStatus());
        assertEquals("PAST_DUE", subscription.getStatus());
        verify(entitlementService).evict(ORG);
    }
}
