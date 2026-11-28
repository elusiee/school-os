package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TrialProvisioningServiceTest {

    private static final UUID ORG = UUID.randomUUID();

    @Mock private PlanRepository planRepository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private PlanEntitlementService entitlementService;
    @Mock private com.empuci.school_mgt_system.modules.identity.repository.UserRepository userRepository;

    private TrialProvisioningService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        service = new TrialProvisioningService(planRepository, subscriptionRepository, entitlementService, userRepository);
        when(planRepository.findByCode(TrialProvisioningService.TRIAL_PLAN_CODE))
                .thenReturn(Optional.of(Plan.builder()
                        .id(UUID.randomUUID())
                        .code("TRIAL")
                        .billingArrangement("FULL_UPFRONT")
                        .build()));
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(invocation -> {
            Subscription subscription = invocation.getArgument(0);
            subscription.setId(UUID.randomUUID());
            return subscription;
        });
    }

    @Test
    void createsOneThirtyDayTrial() {
        service.provisionTrial(ORG);

        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository).save(captor.capture());
        Subscription trial = captor.getValue();
        assertEquals("TRIAL", trial.getStatus());
        assertEquals(ORG, trial.getOrganizationId());
        assertNotNull(trial.getTrialStartedAt());
        assertNotNull(trial.getTrialEndsAt());
        assertEquals(30, java.time.temporal.ChronoUnit.DAYS.between(
                trial.getTrialStartedAt(), trial.getTrialEndsAt()));
        verify(entitlementService).evict(ORG);
    }

    @Test
    void doesNotCreateASecondTrial() {
        when(subscriptionRepository.existsByOrganizationIdAndPlan_Code(ORG, "TRIAL")).thenReturn(true);

        service.provisionTrial(ORG);

        verify(subscriptionRepository, never()).save(any());
    }
}
