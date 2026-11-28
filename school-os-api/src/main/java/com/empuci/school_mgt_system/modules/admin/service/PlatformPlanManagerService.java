package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPlanRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPlanResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceAssignmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformPlanManagerService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;
    private final PlanEntitlementService planEntitlementService;
    private final PlanResourceRepository planResourceRepository;
    private final PlanResourceAssignmentRepository assignmentRepository;
    private final PlatformAuditLogService auditLogService;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformPlanResponse> getAllPlans() {
        List<Plan> plans = adminEntityManager.createQuery(
                        "SELECT p FROM Plan p ORDER BY p.createdAt DESC", Plan.class)
                .getResultList();

        List<PlatformPlanResponse> responseList = new ArrayList<>();
        for (Plan plan : plans) {
            responseList.add(mapToResponse(plan));
        }
        return responseList;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformPlanResponse getPlanById(UUID id) {
        Plan plan = adminEntityManager.find(Plan.class, id);
        if (plan == null) {
            throw new IllegalArgumentException("Target subscription plan not found.");
        }
        return mapToResponse(plan);
    }

    public PlatformPlanResponse createPlan(PlatformPlanRequest request) {
        return createPlan(request, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPlanResponse createPlan(PlatformPlanRequest request, UUID actorAdminId) {
        Plan plan = Plan.builder()
                .name(request.name())
                .code(request.code().toUpperCase())
                .description(request.description())
                .price(request.price())
                .currency(request.currency().toUpperCase())
                .billingInterval(request.billingInterval().toUpperCase())
                .maxUsers(request.maxUsers())
                .maxBranches(request.maxBranches())
                .maxStudents(request.maxStudents())
                .storageLimitMb(request.storageLimitMb())
                .aiCredits(request.aiCredits())
                .isActive(true)
                .isPublic(request.isPublic() == null || request.isPublic())
                .supportLevel(request.supportLevel() == null ? "STANDARD" : request.supportLevel())
                .trialEligible(Boolean.TRUE.equals(request.trialEligible()))
                .prices(request.prices() == null ? Map.of() : Map.copyOf(request.prices()))
                .academicSessionMonths(request.academicSessionMonths())
                .billingArrangement(request.billingArrangement() == null
                        ? "FULL_UPFRONT" : request.billingArrangement())
                .build();

        adminEntityManager.persist(plan);
        adminEntityManager.flush();
        syncLimitAssignments(plan, request);
        auditLogService.record(actorAdminId, null, null, "PLAN_CREATED", "PLAN", plan.getId(),
                "Subscription plan created: " + plan.getName(), null, null,
                Map.of("code", plan.getCode()));
        planEntitlementService.evictAll();
        return mapToResponse(plan);
    }

    public PlatformPlanResponse updatePlan(UUID id, PlatformPlanRequest request) {
        return updatePlan(id, request, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPlanResponse updatePlan(UUID id, PlatformPlanRequest request, UUID actorAdminId) {
        Plan plan = adminEntityManager.find(Plan.class, id);
        if (plan == null) {
            throw new IllegalArgumentException("Target subscription plan not found.");
        }

        plan.setName(request.name());
        plan.setCode(request.code().toUpperCase());
        plan.setDescription(request.description());
        plan.setPrice(request.price());
        plan.setCurrency(request.currency().toUpperCase());
        plan.setBillingInterval(request.billingInterval().toUpperCase());
        plan.setMaxUsers(request.maxUsers());
        plan.setMaxBranches(request.maxBranches());
        plan.setMaxStudents(request.maxStudents());
        plan.setStorageLimitMb(request.storageLimitMb());
        plan.setAiCredits(request.aiCredits());
        plan.setIsPublic(request.isPublic() == null || request.isPublic());
        plan.setSupportLevel(request.supportLevel() == null ? "STANDARD" : request.supportLevel());
        plan.setTrialEligible(Boolean.TRUE.equals(request.trialEligible()));
        plan.setPrices(request.prices() == null ? Map.of() : Map.copyOf(request.prices()));
        plan.setAcademicSessionMonths(request.academicSessionMonths());
        plan.setBillingArrangement(request.billingArrangement() == null
                ? "FULL_UPFRONT" : request.billingArrangement());

        Plan updatedPlan = adminEntityManager.merge(plan);
        adminEntityManager.flush();
        syncLimitAssignments(updatedPlan, request);
        auditLogService.record(actorAdminId, null, null, "PLAN_UPDATED", "PLAN", updatedPlan.getId(),
                "Subscription plan updated: " + updatedPlan.getName(), null, null,
                Map.of("code", updatedPlan.getCode()));
        planEntitlementService.evictAll();
        return mapToResponse(updatedPlan);
    }

    /**
     * The plan form's capacity fields are the single source of truth for limits.
     * They are written to plan_resource_assignments, which is what runtime
     * enforcement actually reads. A blank field means unlimited.
     */
    private void syncLimitAssignments(Plan plan, PlatformPlanRequest request) {
        setLimit(plan, PlanEntitlementService.MAX_USERS, request.maxUsers());
        setLimit(plan, PlanEntitlementService.MAX_BRANCHES, request.maxBranches());
        setLimit(plan, PlanEntitlementService.MAX_STUDENTS, request.maxStudents());
        setLimit(plan, PlanEntitlementService.STORAGE_LIMIT_MB,
                request.storageLimitMb() == null ? null : request.storageLimitMb().longValue());
    }

    private void setLimit(Plan plan, String code, Number value) {
        PlanResource resource = planResourceRepository.findByCode(code).orElse(null);
        if (resource == null) {
            return;
        }
        if (value == null) {
            assignmentRepository.deleteByPlan_IdAndResource_Code(plan.getId(), code);
            return;
        }
        PlanResourceAssignment assignment = assignmentRepository
                .findByPlan_IdAndResource_Code(plan.getId(), code)
                .orElseGet(() -> PlanResourceAssignment.builder()
                        .plan(plan)
                        .resource(resource)
                        .build());
        assignment.setValue(value.toString());
        assignmentRepository.save(assignment);
    }

    public void deletePlan(UUID id) {
        deletePlan(id, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void deletePlan(UUID id, UUID actorAdminId) {
        Plan plan = adminEntityManager.find(Plan.class, id);
        if (plan == null) {
            throw new IllegalArgumentException("Target subscription plan not found.");
        }

        Long usageCount = (Long) adminEntityManager.createQuery(
                        "SELECT COUNT(s) FROM Subscription s WHERE s.plan.id = :planId")
                .setParameter("planId", id)
                .getSingleResult();

        if (usageCount > 0) {
            throw new IllegalStateException("Cannot delete a plan that is actively linked to ongoing SaaS subscriptions.");
        }

        adminEntityManager.remove(plan);
        auditLogService.record(actorAdminId, null, null, "PLAN_DELETED", "PLAN", plan.getId(),
                "Subscription plan deleted: " + plan.getName(), null, null,
                Map.of("code", plan.getCode()));
        planEntitlementService.evictAll();
    }

    public void updatePlanActivation(UUID id, boolean activeState) {
        updatePlanActivation(id, activeState, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void updatePlanActivation(UUID id, boolean activeState, UUID actorAdminId) {
        Plan plan = adminEntityManager.find(Plan.class, id);
        if (plan == null) {
            throw new IllegalArgumentException("Target subscription plan not found.");
        }
        plan.setIsActive(activeState);
        adminEntityManager.merge(plan);
        auditLogService.record(actorAdminId, null, null,
                activeState ? "PLAN_ACTIVATED" : "PLAN_DEACTIVATED", "PLAN", plan.getId(),
                "Subscription plan " + (activeState ? "activated" : "deactivated") + ": " + plan.getName(),
                null, null, Map.of("code", plan.getCode()));
        planEntitlementService.evictAll();
    }

    private PlatformPlanResponse mapToResponse(Plan plan) {
        return new PlatformPlanResponse(
                plan.getId(),
                plan.getName(),
                plan.getCode(),
                plan.getDescription(),
                plan.getPrice(),
                plan.getCurrency(),
                plan.getBillingInterval(),
                plan.getMaxUsers(),
                plan.getMaxBranches(),
                plan.getMaxStudents(),
                plan.getStorageLimitMb(),
                plan.getAiCredits(),
                plan.getIsActive(),
                plan.getIsPublic(),
                plan.getSupportLevel(),
                plan.getTrialEligible(),
                plan.getPrices(),
                plan.getAcademicSessionMonths(),
                plan.getBillingArrangement(),
                plan.getCreatedAt(),
                plan.getUpdatedAt()
        );
    }
}
