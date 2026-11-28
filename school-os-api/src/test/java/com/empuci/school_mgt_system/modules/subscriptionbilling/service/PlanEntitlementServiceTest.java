package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.exception.PlanLimitExceededException;
import com.empuci.school_mgt_system.common.exception.SubscriptionInactiveException;
import com.empuci.school_mgt_system.modules.admin.entity.EntitlementOverride;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.EntitlementOverrideRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceAssignmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.config.SubscriptionBillingProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PlanEntitlementServiceTest {

    private static final UUID ORG = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();

    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private PlanResourceAssignmentRepository assignmentRepository;
    @Mock private PlanResourceRepository resourceRepository;
    @Mock private EntitlementOverrideRepository overrideRepository;
    @Mock private SubscriptionBillingProperties properties;

    private PlanEntitlementService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(properties.enforcePlanResources()).thenReturn(true);
        service = new PlanEntitlementService(
                subscriptionRepository, assignmentRepository, resourceRepository, overrideRepository, properties);
        when(subscriptionRepository.findFirstByOrganizationIdAndStatusInOrderByCreatedAtDesc(eq(ORG), any()))
                .thenReturn(Optional.of(Subscription.builder()
                        .organizationId(ORG)
                        .plan(Plan.builder().id(PLAN_ID).name("Pro").build())
                        .status("ACTIVE")
                        .endDate(OffsetDateTime.now().plusMonths(1))
                        .build()));
        when(overrideRepository.findActive(eq(ORG), any())).thenReturn(List.of());
    }

    @Test
    void returnsAssignedLimitAndFlag() {
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID))
                .thenReturn(List.of(
                        assignment("max_users", "30"),
                        assignment(PlanEntitlementService.REPORT_CARD_GENERATION, "false")));

        assertEquals(30L, service.limit(ORG, PlanEntitlementService.MAX_USERS).orElseThrow());
        assertFalse(service.flag(ORG, PlanEntitlementService.REPORT_CARD_GENERATION, true));
    }

    @Test
    void missingFlagIsDisabledNotEnabled() {
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID)).thenReturn(List.of());

        assertFalse(service.flag(ORG, PlanEntitlementService.REPORT_CARD_GENERATION, false));
        assertThrows(FeatureNotEntitledException.class, () -> service.assertFeatureAllowed(
                ORG, PlanEntitlementService.REPORT_CARD_GENERATION, "report card generation"));
    }

    @Test
    void activeOverrideReplacesPlanValue() {
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID))
                .thenReturn(List.of(assignment("max_users", "30")));
        when(overrideRepository.findActive(eq(ORG), any())).thenReturn(List.of(
                EntitlementOverride.builder()
                        .organizationId(ORG)
                        .resourceCode("max_users")
                        .value("45")
                        .active(true)
                        .build()));

        assertEquals(45L, service.limit(ORG, PlanEntitlementService.MAX_USERS).orElseThrow());
    }

    @Test
    void expiredOverrideIsIgnoredByRepositoryQuery() {
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID))
                .thenReturn(List.of(assignment("max_users", "30")));
        when(overrideRepository.findActive(eq(ORG), any())).thenReturn(List.of());

        assertEquals(30L, service.limit(ORG, PlanEntitlementService.MAX_USERS).orElseThrow());
    }

    @Test
    void noActiveSubscriptionBlocksAllConsumption() {
        when(subscriptionRepository.findFirstByOrganizationIdAndStatusInOrderByCreatedAtDesc(eq(ORG), any()))
                .thenReturn(Optional.empty());

        assertTrue(service.entitlements(ORG).isEmpty());
        assertTrue(service.limit(ORG, PlanEntitlementService.MAX_USERS).isEmpty());
        assertFalse(service.isSubscriptionUsable(ORG));
        assertThrows(SubscriptionInactiveException.class, () -> service.assertFeatureAllowed(
                ORG, PlanEntitlementService.REPORT_CARD_GENERATION, "report card generation"));
        assertThrows(SubscriptionInactiveException.class, () -> service.assertWithinLimit(
                ORG, PlanEntitlementService.MAX_USERS, 0, 1, "users"));
    }

    @Test
    void validTrialIsUsableAndExposedAsCurrent() {
        OffsetDateTime trialStart = OffsetDateTime.now().minusDays(2);
        OffsetDateTime trialEnd = OffsetDateTime.now().plusDays(28);
        Subscription trial = Subscription.builder()
                .organizationId(ORG)
                .plan(Plan.builder().id(PLAN_ID).name("Trial").build())
                .status("TRIAL")
                .startDate(trialStart)
                .endDate(trialEnd)
                .trialStartedAt(trialStart)
                .trialEndsAt(trialEnd)
                .build();
        when(subscriptionRepository.findFirstByOrganizationIdAndStatusInOrderByCreatedAtDesc(eq(ORG), any()))
                .thenReturn(Optional.of(trial));

        assertTrue(service.isSubscriptionUsable(ORG));
        assertSame(trial, service.currentSubscription(ORG));
        assertDoesNotThrow(() -> service.assertSubscriptionUsable(ORG));
    }

    @Test
    void expiredTrialIsNotUsable() {
        OffsetDateTime past = OffsetDateTime.now().minusDays(1);
        when(subscriptionRepository.findFirstByOrganizationIdAndStatusInOrderByCreatedAtDesc(eq(ORG), any()))
                .thenReturn(Optional.of(Subscription.builder()
                        .organizationId(ORG)
                        .plan(Plan.builder().id(PLAN_ID).name("Trial").build())
                        .status("TRIAL")
                        .startDate(past.minusDays(29))
                        .endDate(past)
                        .trialStartedAt(past.minusDays(29))
                        .trialEndsAt(past)
                        .build()));

        assertFalse(service.isSubscriptionUsable(ORG));
        assertNull(service.currentSubscription(ORG));
        assertThrows(SubscriptionInactiveException.class, () -> service.assertSubscriptionUsable(ORG));
    }

    @Test
    void expiredSubscriptionIsNotUsable() {
        when(subscriptionRepository.findFirstByOrganizationIdAndStatusInOrderByCreatedAtDesc(eq(ORG), any()))
                .thenReturn(Optional.of(Subscription.builder()
                        .organizationId(ORG)
                        .plan(Plan.builder().id(PLAN_ID).name("Pro").build())
                        .status("ACTIVE")
                        .endDate(OffsetDateTime.now().minusDays(1))
                        .build()));

        assertFalse(service.isSubscriptionUsable(ORG));
    }

    @Test
    void blocksWriteWhenLimitWouldBeExceeded() {
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID))
                .thenReturn(List.of(assignment("max_users", "30")));

        PlanLimitExceededException ex = assertThrows(PlanLimitExceededException.class,
                () -> service.assertWithinLimit(ORG, PlanEntitlementService.MAX_USERS, 29, 2, "users"));
        assertFalse(ex.getMessage().isBlank());
    }

    @Test
    void blocksDisabledFeature() {
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID))
                .thenReturn(List.of(assignment(PlanEntitlementService.REPORT_CARD_GENERATION, "false")));

        assertThrows(FeatureNotEntitledException.class, () -> service.assertFeatureAllowed(
                ORG, PlanEntitlementService.REPORT_CARD_GENERATION, "report card generation"));
    }

    @Test
    void entitlementsDoNotLeakBetweenOrganisations() {
        UUID otherOrg = UUID.randomUUID();
        when(subscriptionRepository.findFirstByOrganizationIdAndStatusInOrderByCreatedAtDesc(eq(otherOrg), any()))
                .thenReturn(Optional.empty());
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID))
                .thenReturn(List.of(assignment("max_users", "30")));

        assertTrue(service.entitlements(otherOrg).isEmpty());
        assertTrue(service.limit(otherOrg, PlanEntitlementService.MAX_USERS).isEmpty());
        assertEquals(30L, service.limit(ORG, PlanEntitlementService.MAX_USERS).orElseThrow());
    }

    @Test
    void enforcementCanBeDisabled() {
        when(properties.enforcePlanResources()).thenReturn(false);
        PlanEntitlementService disabled = new PlanEntitlementService(
                subscriptionRepository, assignmentRepository, resourceRepository, overrideRepository, properties);
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID))
                .thenReturn(List.of(assignment("max_users", "1")));

        assertDoesNotThrow(() -> disabled.assertWithinLimit(
                ORG, PlanEntitlementService.MAX_USERS, 99, 1, "users"));
    }

    private PlanResourceAssignment assignment(String code, String value) {
        return PlanResourceAssignment.builder()
                .plan(Plan.builder().id(PLAN_ID).build())
                .resource(PlanResource.builder().code(code).name(code).type("LIMIT").isActive(true).build())
                .value(value)
                .build();
    }
}
