package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSubscriptionCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class PlatformSubscriptionManagerService {

    @PersistenceContext(unitName = "admin")
    private EntityManager adminEntityManager;

    @Autowired
    private PlanEntitlementService planEntitlementService;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformSubscriptionResponse> getAllSubscriptions() {
        List<Subscription> subscriptions = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s JOIN FETCH s.plan ORDER BY s.createdAt DESC", Subscription.class)
                .getResultList();

        List<PlatformSubscriptionResponse> responseList = new ArrayList<>();
        for (Subscription sub : subscriptions) {
            responseList.add(mapToResponse(sub));
        }
        return responseList;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformSubscriptionResponse getSubscriptionById(UUID subscriptionId) {
        Subscription sub = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s JOIN FETCH s.plan WHERE s.id = :id", Subscription.class)
                .setParameter("id", subscriptionId)
                .getSingleResult();
        return mapToResponse(sub);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformSubscriptionResponse getSubscriptionByOrganizationId(UUID organizationId) {
        Subscription sub = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s JOIN FETCH s.plan WHERE s.organizationId = :orgId ORDER BY s.createdAt DESC", Subscription.class)
                .setParameter("orgId", organizationId)
                .setMaxResults(1)
                .getSingleResult();
        return mapToResponse(sub);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformSubscriptionResponse createSubscription(PlatformSubscriptionCreateRequest request) {
        Plan plan = adminEntityManager.find(Plan.class, request.planId());
        if (plan == null) {
            throw new IllegalArgumentException("Target subscription plan context not found.");
        }

        // De-activate old history ledgers to avoid overlap collisions
        adminEntityManager.createQuery("UPDATE Subscription s SET s.status = 'EXPIRED' WHERE s.organizationId = :orgId AND s.status = 'ACTIVE'")
                .setParameter("orgId", request.organizationId())
                .executeUpdate();

        int months = request.durationMonths() == null || request.durationMonths() <= 0 ? 1 : request.durationMonths();
        OffsetDateTime now = OffsetDateTime.now();

        Subscription sub = Subscription.builder()
                .organizationId(request.organizationId())
                .plan(plan)
                .status("ACTIVE")
                .startDate(now)
                .endDate(now.plusMonths(months))
                .autoRenew(true)
                .build();

        adminEntityManager.persist(sub);
        planEntitlementService.evict(request.organizationId());
        return mapToResponse(sub);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void updateSubscriptionStatus(UUID subscriptionId, String newStatus) {
        Subscription sub = adminEntityManager.find(Subscription.class, subscriptionId);
        if (sub == null) {
            throw new IllegalArgumentException("Target subscription record not found.");
        }

        sub.setStatus(newStatus);
        if ("CANCELLED".equals(newStatus) || "EXPIRED".equals(newStatus)) {
            sub.setEndDate(OffsetDateTime.now());
        }
        adminEntityManager.merge(sub);
        planEntitlementService.evict(sub.getOrganizationId());
    }

    private PlatformSubscriptionResponse mapToResponse(Subscription sub) {
        return new PlatformSubscriptionResponse(
                sub.getId(),
                sub.getOrganizationId(),
                sub.getPlan().getId(),
                sub.getPlan().getName(),
                sub.getStatus(),
                sub.getStartDate(),
                sub.getEndDate(),
                sub.getAutoRenew(),
                sub.getExternalSubscriptionId()
        );
    }
}
