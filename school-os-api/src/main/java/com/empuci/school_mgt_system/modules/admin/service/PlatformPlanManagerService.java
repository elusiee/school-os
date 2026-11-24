package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPlanRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPlanResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformPlanManagerService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;
    private final PlanEntitlementService planEntitlementService;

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

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPlanResponse createPlan(PlatformPlanRequest request) {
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
                .isPublic(true)
                .build();

        adminEntityManager.persist(plan);
        planEntitlementService.evictAll();
        return mapToResponse(plan);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPlanResponse updatePlan(UUID id, PlatformPlanRequest request) {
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

        Plan updatedPlan = adminEntityManager.merge(plan);
        planEntitlementService.evictAll();
        return mapToResponse(updatedPlan);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void deletePlan(UUID id) {
        Plan plan = adminEntityManager.find(Plan.class, id);
        if (plan == null) {
            throw new IllegalArgumentException("Target subscription plan not found.");
        }

        // Safety check to ensure we do not delete a plan actively attached to subscribers
        Long usageCount = (Long) adminEntityManager.createQuery(
                        "SELECT COUNT(s) FROM Subscription s WHERE s.plan.id = :planId")
                .setParameter("planId", id)
                .getSingleResult();

        if (usageCount > 0) {
            throw new IllegalStateException("Cannot delete a plan that is actively linked to ongoing SaaS subscriptions.");
        }

        adminEntityManager.remove(plan);
        planEntitlementService.evictAll();
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void updatePlanActivation(UUID id, boolean activeState) {
        Plan plan = adminEntityManager.find(Plan.class, id);
        if (plan == null) {
            throw new IllegalArgumentException("Target subscription plan not found.");
        }
        plan.setIsActive(activeState);
        adminEntityManager.merge(plan);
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
                plan.getCreatedAt(),
                plan.getUpdatedAt()
        );
    }
}
