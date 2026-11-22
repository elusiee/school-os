package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.exception.PlanLimitExceededException;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PlanEntitlementServiceTest {

    private static final UUID ORG = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();

    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private PlanResourceAssignmentRepository assignmentRepository;
    @Mock private PlanResourceRepository resourceRepository;
    @Mock private SubscriptionBillingProperties properties;

    private PlanEntitlementService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(properties.enforcePlanResources()).thenReturn(true);
        service = new PlanEntitlementService(
                subscriptionRepository, assignmentRepository, resourceRepository, properties);
        when(subscriptionRepository.findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(ORG, "ACTIVE"))
                .thenReturn(Optional.of(Subscription.builder()
                        .organizationId(ORG)
                        .plan(Plan.builder().id(PLAN_ID).name("Pro").build())
                        .status("ACTIVE")
                        .endDate(OffsetDateTime.now().plusMonths(1))
                        .build()));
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
    void fallsBackToCatalogDefaultWhenNotAssigned() {
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID)).thenReturn(List.of());
        when(resourceRepository.findByCode(anyString())).thenAnswer(invocation -> {
            String code = invocation.getArgument(0);
            return Optional.of(PlanResource.builder()
                    .code(code)
                    .type(PlanEntitlementService.REPORT_CARD_GENERATION.equals(code) ? "FLAG" : "LIMIT")
                    .defaultValue("true")
                    .isActive(true)
                    .build());
        });

        assertTrue(service.flag(ORG, PlanEntitlementService.REPORT_CARD_GENERATION, false));
    }

    @Test
    void noActiveSubscriptionMeansNoAssignedResources() {
        when(subscriptionRepository.findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(ORG, "ACTIVE"))
                .thenReturn(Optional.empty());

        assertTrue(service.entitlements(ORG).isEmpty());
        assertTrue(service.limit(ORG, PlanEntitlementService.MAX_USERS).isEmpty());
    }

    @Test
    void blocksWriteWhenLimitWouldBeExceeded() {
        when(assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(PLAN_ID))
                .thenReturn(List.of(assignment("max_users", "30")));
        when(resourceRepository.findByCode("max_users")).thenReturn(Optional.empty());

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
    void enforcementCanBeDisabled() {
        when(properties.enforcePlanResources()).thenReturn(false);
        PlanEntitlementService disabled = new PlanEntitlementService(
                subscriptionRepository, assignmentRepository, resourceRepository, properties);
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
