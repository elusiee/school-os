package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlanResourceCreateRequest;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceAssignmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Plan resource mutations must be auditable and must not silently lose an audit write. */
@ExtendWith(MockitoExtension.class)
class PlatformPlanResourceAuditTest {

    @Mock private PlanRepository planRepository;
    @Mock private PlanResourceRepository resourceRepository;
    @Mock private PlanResourceAssignmentRepository assignmentRepository;
    @Mock private PlanEntitlementService entitlementService;
    @Mock private PlatformAuditLogService auditLogService;
    @InjectMocks private PlatformPlanResourceService service;

    private final UUID actor = UUID.randomUUID();

    @Test
    void catalogueCreateIsAudited() {
        PlanResourceCreateRequest request = new PlanResourceCreateRequest(
                "reports", "Reports", "FLAG", null, "Reports module", "true");
        when(resourceRepository.findByCode("reports")).thenReturn(Optional.empty());
        when(resourceRepository.save(any(PlanResource.class))).thenAnswer(invocation -> {
            PlanResource resource = invocation.getArgument(0);
            resource.setId(UUID.randomUUID());
            return resource;
        });

        service.createResource(request, actor);

        verify(auditLogService).record(eq(actor), isNull(), isNull(), eq("PLAN_RESOURCE_CREATED"),
                eq("PLAN_RESOURCE"), any(), anyString(), isNull(), isNull(), anyMap(), eq(true));
    }

    @Test
    void failedCatalogueCreateWritesFailureAudit() {
        PlanResourceCreateRequest request = new PlanResourceCreateRequest(
                "reports", "Reports", "FLAG", null, null, "true");
        when(resourceRepository.findByCode("reports"))
                .thenReturn(Optional.of(PlanResource.builder().id(UUID.randomUUID()).code("reports").build()));

        assertThrows(IllegalArgumentException.class, () -> service.createResource(request, actor));

        verify(auditLogService).record(eq(actor), isNull(), isNull(), eq("PLAN_RESOURCE_CREATED"),
                eq("PLAN_RESOURCE"), isNull(), anyString(), isNull(), isNull(), anyMap(), eq(false));
    }

    @Test
    void assignmentChangeIsAuditedWithBeforeAndAfter() {
        UUID planId = UUID.randomUUID();
        Plan plan = Plan.builder().id(planId).code("PRO").build();
        PlanResource resource = PlanResource.builder().id(UUID.randomUUID()).code("reports").type("FLAG").build();
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(resourceRepository.findByCode("reports")).thenReturn(Optional.of(resource));
        when(assignmentRepository.findByPlan_IdAndResource_Code(planId, "reports")).thenReturn(Optional.empty());

        service.setPlanResource(planId, "reports", "false", actor);

        verify(auditLogService).record(eq(actor), isNull(), isNull(), eq("PLAN_RESOURCE_ASSIGNED"),
                eq("PLAN"), eq(planId), anyString(), isNull(), isNull(), anyMap(), eq(true));
        verify(entitlementService).evictAll();
    }
}
