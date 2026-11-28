package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Provisions the one configurable 30-day trial a new school receives at registration. */
@Service
@RequiredArgsConstructor
public class TrialProvisioningService {

    public static final String TRIAL_PLAN_CODE = "TRIAL";
    private static final int TRIAL_DAYS = 30;

    private final PlanRepository planRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PlanEntitlementService entitlementService;
    private final UserRepository userRepository;

    /** The registration owner is the first billable staff account. */
    public void assertOwnerSlotAvailable(UUID organizationId) {
        entitlementService.assertWithinLimit(
                organizationId,
                PlanEntitlementService.MAX_USERS,
                userRepository.countActiveStaffByOrganizationId(organizationId),
                1,
                "staff accounts"
        );
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void provisionTrial(UUID organizationId) {
        if (subscriptionRepository.existsByOrganizationIdAndPlan_Code(organizationId, TRIAL_PLAN_CODE)) {
            return;
        }
        Plan trialPlan = planRepository.findByCode(TRIAL_PLAN_CODE)
                .orElseThrow(() -> new IllegalStateException("The configurable TRIAL plan is missing."));

        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime expiry = now.plusDays(TRIAL_DAYS);
        Subscription trial = Subscription.builder()
                .organizationId(organizationId)
                .plan(trialPlan)
                .status("TRIAL")
                .startDate(now)
                .endDate(expiry)
                .trialStartedAt(now)
                .trialEndsAt(expiry)
                .billingArrangement(trialPlan.getBillingArrangement())
                .autoRenew(false)
                .build();
        subscriptionRepository.save(trial);
        entitlementService.evict(organizationId);
    }
}
