package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.EntitlementOverrideRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPlanRequest;
import com.empuci.school_mgt_system.modules.admin.entity.EntitlementOverride;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import com.empuci.school_mgt_system.modules.admin.repository.EntitlementOverrideRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceAssignmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Audits are written from the owning services and fail with the mutation. */
@ExtendWith(MockitoExtension.class)
class PlatformCommercialAuditServiceTest {

    @Mock private EntityManager adminEntityManager;
    @Mock private PlanEntitlementService planEntitlementService;
    @Mock private PlanResourceRepository planResourceRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private PlanResourceAssignmentRepository assignmentRepository;
    @Mock private PlatformAuditLogService auditLogService;
    @InjectMocks private PlatformPlanManagerService planService;

    @Mock private EntitlementOverrideRepository overrideRepository;
    @InjectMocks private PlatformEntitlementOverrideService overrideService;

    private final UUID actor = UUID.randomUUID();
    private final UUID organizationId = UUID.randomUUID();

    @Test
    void planCreateAndActivationWriteSafeAuditEntries() {
        UUID planId = UUID.randomUUID();
        doAnswer(invocation -> {
            Plan plan = invocation.getArgument(0);
            plan.setId(planId);
            return null;
        }).when(adminEntityManager).persist(any(Plan.class));

        planService.createPlan(planRequest(), actor);

        verify(auditLogService).record(eq(actor), isNull(), isNull(), eq("PLAN_CREATED"),
                eq("PLAN"), eq(planId), anyString(), isNull(), isNull(), anyMap());

        Plan plan = Plan.builder().id(planId).name("Pro").code("PRO").isActive(false).build();
        when(adminEntityManager.find(Plan.class, planId)).thenReturn(plan);
        planService.updatePlanActivation(planId, true, actor);

        assertThat(plan.getIsActive()).isTrue();
        verify(auditLogService).record(eq(actor), isNull(), isNull(), eq("PLAN_ACTIVATED"),
                eq("PLAN"), eq(planId), anyString(), isNull(), isNull(), anyMap());
    }

    @Test
    @SuppressWarnings("unchecked")
    void planDeleteWritesAuditBeforeEviction() {
        UUID planId = UUID.randomUUID();
        Plan plan = Plan.builder().id(planId).name("Pro").code("PRO").build();
        TypedQuery<Long> query = mock(TypedQuery.class);
        when(adminEntityManager.find(Plan.class, planId)).thenReturn(plan);
        when(adminEntityManager.createQuery(anyString())).thenReturn(query);
        when(query.setParameter("planId", planId)).thenReturn(query);
        when(query.getSingleResult()).thenReturn(0L);

        planService.deletePlan(planId, actor);

        verify(adminEntityManager).remove(plan);
        verify(auditLogService).record(eq(actor), isNull(), isNull(), eq("PLAN_DELETED"),
                eq("PLAN"), eq(planId), anyString(), isNull(), isNull(), anyMap());
        verify(planEntitlementService).evictAll();
    }

    @Test
    void overrideCreateAndRevokeAuditTheReason() {
        UUID overrideId = UUID.randomUUID();
        PlanResource resource = PlanResource.builder()
                .id(UUID.randomUUID()).code("max_users").type("LIMIT").isActive(true).build();
        when(organizationRepository.existsById(organizationId)).thenReturn(true);
        when(planResourceRepository.findByCode("max_users")).thenReturn(Optional.of(resource));
        when(overrideRepository.save(any(EntitlementOverride.class))).thenAnswer(invocation -> {
            EntitlementOverride saved = invocation.getArgument(0);
            saved.setId(overrideId);
            return saved;
        });

        overrideService.create(new EntitlementOverrideRequest(
                organizationId, "max_users", "250", "exam season capacity",
                java.time.OffsetDateTime.now().plusDays(30)), actor);

        verify(auditLogService).record(eq(actor), eq(organizationId), isNull(),
                eq("ENTITLEMENT_OVERRIDE_CREATED"), eq("ENTITLEMENT_OVERRIDE"), eq(overrideId),
                anyString(), isNull(), isNull(), argThat(map ->
                        "max_users".equals(map.get("resourceCode"))
                                && "exam season capacity".equals(map.get("reason"))));

        EntitlementOverride override = EntitlementOverride.builder()
                .id(overrideId).organizationId(organizationId).resourceCode("max_users")
                .value("250").reason("exam season capacity").active(true).build();
        when(overrideRepository.findById(overrideId)).thenReturn(Optional.of(override));

        overrideService.revoke(overrideId, actor);

        verify(auditLogService).record(eq(actor), eq(organizationId), isNull(),
                eq("ENTITLEMENT_OVERRIDE_REVOKED"), eq("ENTITLEMENT_OVERRIDE"), eq(overrideId),
                anyString(), isNull(), isNull(), argThat(map ->
                        "exam season capacity".equals(map.get("reason"))));
    }

    @Test
    void listReturnsAllOverridesWhenOrganisationIsAbsentAndScopesWhenPresent() {
        UUID otherOrg = UUID.randomUUID();
        EntitlementOverride mine = EntitlementOverride.builder()
                .id(UUID.randomUUID()).organizationId(organizationId).resourceCode("reports").active(true).build();
        EntitlementOverride theirs = EntitlementOverride.builder()
                .id(UUID.randomUUID()).organizationId(otherOrg).resourceCode("reports").active(true).build();
        when(overrideRepository.findAll()).thenReturn(java.util.List.of(mine, theirs));

        assertThat(overrideService.list(null)).hasSize(2);
        assertThat(overrideService.list(organizationId)).extracting("id").containsExactly(mine.getId());
    }

    @Test
    void createRejectsNullPastAndCurrentExpiry() {
        when(organizationRepository.existsById(organizationId)).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> overrideService.create(
                new EntitlementOverrideRequest(organizationId, "max_users", "2", "reason", null), actor));
        assertThrows(IllegalArgumentException.class, () -> overrideService.create(
                new EntitlementOverrideRequest(organizationId, "max_users", "2", "reason",
                        java.time.OffsetDateTime.now().minusDays(1)), actor));
        assertThrows(IllegalArgumentException.class, () -> overrideService.create(
                new EntitlementOverrideRequest(organizationId, "max_users", "2", "reason",
                        java.time.OffsetDateTime.now()), actor));
        verifyNoInteractions(auditLogService);
    }

    @Test
    void createRejectsUnknownOrganisation() {
        EntitlementOverrideRequest request = new EntitlementOverrideRequest(organizationId, "max_users", "2",
                "reason", java.time.OffsetDateTime.now().plusDays(1));

        assertThrows(IllegalArgumentException.class, () -> overrideService.create(request, actor));
        verify(organizationRepository).existsById(organizationId);
        verifyNoInteractions(planResourceRepository);
    }

    private PlatformPlanRequest planRequest() {
        return new PlatformPlanRequest("Pro", "pro", "Pro plan", BigDecimal.TEN, "NGN", "MONTHLY",
                100, 5, 1000, 1024L, 100, true, "STANDARD", false, null, 12, "FULL_UPFRONT");
    }
}
