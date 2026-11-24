package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformOrganizationCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformOrganizationDetailResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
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
public class PlatformOrganizationManagerService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private final EntityManager schoolEntityManager;

    private final PlanEntitlementService planEntitlementService;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    @SuppressWarnings("unchecked")
    public List<PlatformOrganizationDetailResponse> getOrganizations() {
        List<Object[]> rawOrgs = schoolEntityManager.createNativeQuery(
                "SELECT id, name, slug, email, address, phone, lifecycle_status, " +
                        "deletion_requested_at, deletion_scheduled_for, deletion_reason " +
                        "FROM organizations ORDER BY name").getResultList();

        List<PlatformOrganizationDetailResponse> list = new ArrayList<>();
        for (Object[] row : rawOrgs) {
            UUID id = (UUID) row[0];

            List<Subscription> subs = adminEntityManager.createQuery(
                            "SELECT s FROM Subscription s JOIN FETCH s.plan WHERE s.organizationId = :orgId", Subscription.class)
                    .setParameter("orgId", id).getResultList();

            list.add(PlatformOrganizationDetailResponse.builder()
                    .id(id)
                    .name((String) row[1])
                    .slug((String) row[2])
                    .email((String) row[3])
                    .address((String) row[4])
                    .phone((String) row[5])
                    .lifecycleStatus((String) row[6])
                    .deletionRequestedAt(toInstant(row[7]))
                    .deletionScheduledFor(toInstant(row[8]))
                    .deletionReason((String) row[9])
                    .subscriptionStatus(subs.isEmpty() ? "UNLINKED" : subs.getFirst().getStatus())
                    .activePlanName(subs.isEmpty() ? "NONE" : subs.getFirst().getPlan().getName())
                    .build());
        }
        return list;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformOrganizationDetailResponse getOrganization(UUID orgId) {
        Object[] row = (Object[]) schoolEntityManager.createNativeQuery(
                        "SELECT id, name, slug, email, address, phone, lifecycle_status, " +
                                "deletion_requested_at, deletion_scheduled_for, deletion_reason " +
                                "FROM organizations WHERE id = :orgId")
                .setParameter("orgId", orgId).getSingleResult();

        List<Subscription> subs = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s JOIN FETCH s.plan WHERE s.organizationId = :orgId", Subscription.class)
                .setParameter("orgId", orgId).getResultList();

        return PlatformOrganizationDetailResponse.builder()
                .id(orgId)
                .name((String) row[1])
                .slug((String) row[2])
                .email((String) row[3])
                .address((String) row[4])
                .phone((String) row[5])
                .lifecycleStatus((String) row[6])
                .deletionRequestedAt(toInstant(row[7]))
                .deletionScheduledFor(toInstant(row[8]))
                .deletionReason((String) row[9])
                .subscriptionStatus(subs.isEmpty() ? "UNLINKED" : subs.getFirst().getStatus())
                .activePlanName(subs.isEmpty() ? "NONE" : subs.getFirst().getPlan().getName())
                .build();
    }

    /** Native queries may hand back {@link java.sql.Timestamp} or an {@link java.time.OffsetDateTime}. */
    private static java.time.Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof java.sql.Timestamp timestamp) return timestamp.toInstant();
        if (value instanceof java.time.OffsetDateTime offset) return offset.toInstant();
        if (value instanceof java.time.Instant instant) return instant;
        if (value instanceof java.time.LocalDateTime local) return local.toInstant(java.time.ZoneOffset.UTC);
        return null;
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformOrganizationDetailResponse createOrganization(PlatformOrganizationCreateRequest request) {
        UUID newOrgId = UUID.randomUUID();
        Plan plan = adminEntityManager.find(Plan.class, request.getPlanId());
        if (plan == null) throw new IllegalArgumentException("Plan Context not found.");

        schoolEntityManager.createNativeQuery(
                        "INSERT INTO organizations (id, name, slug, email, address, phone) VALUES (:id, :name, :slug, :email, :address, :phone)")
                .setParameter("id", newOrgId).setParameter("name", request.getName()).setParameter("slug", request.getSlug())
                .setParameter("email", request.getEmail()).setParameter("address", request.getAddress()).setParameter("phone", request.getPhone())
                .executeUpdate();

        Subscription sub = Subscription.builder()
                .organizationId(newOrgId).plan(plan).status("ACTIVE")
                .startDate(OffsetDateTime.now()).endDate(OffsetDateTime.now().plusMonths(1))
                .build();
        adminEntityManager.persist(sub);
        planEntitlementService.evict(newOrgId);

        return getOrganization(newOrgId);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void updateStatus(UUID orgId, String status) {
        adminEntityManager.createQuery("UPDATE Subscription s SET s.status = :status, s.updatedAt = :now WHERE s.organizationId = :orgId")
                .setParameter("status", status).setParameter("now", OffsetDateTime.now()).setParameter("orgId", orgId)
                .executeUpdate();
        planEntitlementService.evict(orgId);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<?> getNestedTenantInfo(UUID orgId, String segment) {
        String baseQuery;

        switch (segment) {
            case "users":
                baseQuery = "SELECT id, email, first_name, last_name, is_active FROM users WHERE organization_id = :orgId";
                break;
            case "branches":
                baseQuery = "SELECT id, name, is_default, address FROM branches WHERE organization_id = :orgId";
                break;
            case "audit-logs":
                baseQuery = "SELECT id, action, entity_type, details, created_at FROM audit_logs WHERE organization_id = :orgId";
                break;
            default:
                throw new IllegalArgumentException("Unsupported operational nested metadata segment.");
        }

        return schoolEntityManager.createNativeQuery(baseQuery)
                .setParameter("orgId", orgId)
                .getResultList();
    }


    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<?> getNestedPlatformInfo(UUID orgId, String segment) {
        return switch (segment) {
            case "payments" -> adminEntityManager.createQuery("SELECT p FROM Payment p WHERE p.organizationId = :orgId").setParameter("orgId", orgId).getResultList();
            case "subscription" -> adminEntityManager.createQuery("SELECT s FROM Subscription s WHERE s.organizationId = :orgId").setParameter("orgId", orgId).getResultList();
            default -> throw new IllegalArgumentException("Unsupported operational nested platform segment.");
        };
    }
}
