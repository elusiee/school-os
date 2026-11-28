package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSubscriptionCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformInstalmentResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionInstalment;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionInstalmentRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PlatformSubscriptionManagerService {

    /** Full platform subscription taxonomy. TRIAL remains TRIAL: it is never relabelled ACTIVE. */
    private static final Set<String> SUPPORTED_STATUSES = Set.of(
            "TRIAL", "ACTIVE", "PAST_DUE", "SUSPENDED", "CANCELLED", "EXPIRED");

    /**
     * Explicit admin lifecycle matrix. EXPIRED is owned exclusively by the expiry
     * scheduler and CANCELLED is terminal; there is deliberately no manual expire path.
     */
    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            "TRIAL", Set.of("ACTIVE", "SUSPENDED", "CANCELLED"),
            "ACTIVE", Set.of("SUSPENDED", "CANCELLED"),
            "PAST_DUE", Set.of("ACTIVE", "SUSPENDED", "CANCELLED"),
            "SUSPENDED", Set.of("ACTIVE", "CANCELLED"),
            "CANCELLED", Set.of(),
            "EXPIRED", Set.of());

    @PersistenceContext(unitName = "admin")
    private EntityManager adminEntityManager;

    @Autowired
    private PlanEntitlementService planEntitlementService;

    @Autowired
    private PlatformAuditLogService auditLogService;

    @Autowired
    private SubscriptionInstalmentRepository instalmentRepository;


    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformSubscriptionResponse> getAllSubscriptions() {
        return getAllSubscriptions(null, null, null);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformSubscriptionResponse> getAllSubscriptions(UUID organizationId, UUID planId, String status) {
        List<Subscription> subscriptions = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s JOIN FETCH s.plan ORDER BY s.createdAt DESC", Subscription.class)
                .getResultList();

        String normalizedStatus = status == null || status.isBlank()
                ? null : status.trim().toUpperCase(Locale.ROOT);
        List<PlatformSubscriptionResponse> responseList = new ArrayList<>();
        for (Subscription sub : subscriptions) {
            if (organizationId != null && !organizationId.equals(sub.getOrganizationId())) {
                continue;
            }
            if (planId != null && (sub.getPlan() == null || !planId.equals(sub.getPlan().getId()))) {
                continue;
            }
            if (normalizedStatus != null && !normalizedStatus.equalsIgnoreCase(sub.getStatus())) {
                continue;
            }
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

    /**
     * Org-scoped lookup. An organisation without a subscription is a normal
     * state (same semantics as the tenant /current endpoint), so return null
     * instead of propagating NoResultException as a 404/500.
     */
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformSubscriptionResponse getSubscriptionByOrganizationId(UUID organizationId) {
        Subscription sub = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s JOIN FETCH s.plan WHERE s.organizationId = :orgId ORDER BY s.createdAt DESC", Subscription.class)
                .setParameter("orgId", organizationId)
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .orElse(null);
        return sub == null ? null : mapToResponse(sub);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformSubscriptionResponse createSubscription(PlatformSubscriptionCreateRequest request) {
        return createSubscription(request, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformSubscriptionResponse createSubscription(PlatformSubscriptionCreateRequest request, UUID actorAdminId) {
        Plan plan = adminEntityManager.find(Plan.class, request.planId());
        if (plan == null) {
            throw new IllegalArgumentException("Target subscription plan context not found.");
        }

        int months = request.durationMonths() == null || request.durationMonths() <= 0 ? 1 : request.durationMonths();
        OffsetDateTime now = OffsetDateTime.now();

        // Retire any prior ACTIVE subscription through the same validated/audited
        // lifecycle path used by administrative status changes. This replacement
        // expiry is deterministic provisioning behaviour, not a manual expire action.
        expireForReplacement(request.organizationId(), actorAdminId, now);

        Subscription sub = Subscription.builder()
                .organizationId(request.organizationId())
                .plan(plan)
                .status("ACTIVE")
                .startDate(now)
                .endDate(now.plusMonths(months))
                .billingArrangement(plan.getBillingArrangement() == null ? "FULL_UPFRONT" : plan.getBillingArrangement())
                .instalmentCount("MONTHLY_INSTALMENTS".equalsIgnoreCase(plan.getBillingArrangement()) ? months : null)
                .autoRenew(true)
                .build();

        adminEntityManager.persist(sub);
        adminEntityManager.flush();
        auditLogService.record(actorAdminId, request.organizationId(), null, "SUBSCRIPTION_PROVISIONED",
                "SUBSCRIPTION", sub.getId(), "Subscription provisioned on plan " + plan.getName(),
                null, null, Map.of("planId", plan.getId().toString(), "status", sub.getStatus()));
        planEntitlementService.evict(request.organizationId());
        return mapToResponse(sub);
    }

    /**
     * Expires the prior ACTIVE subscription when a new one is provisioned.
     * This is the only non-scheduler path to EXPIRED and is intentionally private:
     * it cannot be invoked as an arbitrary manual lifecycle transition.
     */
    private void expireForReplacement(UUID organizationId, UUID actorAdminId, OffsetDateTime now) {
        List<Subscription> previous = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s WHERE s.organizationId = :orgId AND s.status = 'ACTIVE'",
                        Subscription.class)
                .setParameter("orgId", organizationId)
                .getResultList();
        for (Subscription sub : previous) {
            String currentStatus = normalizeStatus(sub.getStatus());
            if (!"ACTIVE".equals(currentStatus)) {
                throw new IllegalArgumentException(
                        "Invalid subscription status transition: " + currentStatus + " -> EXPIRED");
            }
            sub.setStatus("EXPIRED");
            sub.setEndDate(now);
            adminEntityManager.merge(sub);
            auditLogService.record(actorAdminId, sub.getOrganizationId(), null, "SUBSCRIPTION_EXPIRED_ON_REPLACEMENT",
                    "SUBSCRIPTION", sub.getId(), "Previous subscription expired by replacement",
                    null, null, Map.of("fromStatus", currentStatus, "toStatus", "EXPIRED", "replacementAt", now.toString()));
            planEntitlementService.evict(sub.getOrganizationId());
        }
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void updateSubscriptionStatus(UUID subscriptionId, String newStatus) {
        updateSubscriptionStatus(subscriptionId, newStatus, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void updateSubscriptionStatus(UUID subscriptionId, String newStatus, UUID actorAdminId) {
        Subscription sub = adminEntityManager.find(Subscription.class, subscriptionId);
        if (sub == null) {
            throw new IllegalArgumentException("Target subscription record not found.");
        }

        String currentStatus = normalizeStatus(sub.getStatus());
        String targetStatus = normalizeStatus(newStatus);
        if (!SUPPORTED_STATUSES.contains(targetStatus)) {
            throw new IllegalArgumentException("Unsupported subscription status: " + newStatus);
        }
        if (!ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of()).contains(targetStatus)) {
            throw new IllegalArgumentException(
                    "Invalid subscription status transition: " + currentStatus + " -> " + targetStatus);
        }

        sub.setStatus(targetStatus);
        if ("CANCELLED".equals(targetStatus)) {
            sub.setEndDate(OffsetDateTime.now());
        }
        adminEntityManager.merge(sub);

        auditLogService.record(actorAdminId, sub.getOrganizationId(), null,
                lifecycleAction(currentStatus, targetStatus), "SUBSCRIPTION", sub.getId(),
                "Subscription status changed from " + currentStatus + " to " + targetStatus,
                null, null, Map.of("fromStatus", currentStatus, "toStatus", targetStatus));
        planEntitlementService.evict(sub.getOrganizationId());
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformInstalmentResponse> getInstalments(UUID organizationId, UUID subscriptionId,
                                                           String status, OffsetDateTime dueFrom, OffsetDateTime dueTo) {
        String normalizedStatus = status == null || status.isBlank()
                ? "" : status.trim().toUpperCase(Locale.ROOT);
        OffsetDateTime from = dueFrom == null
                ? OffsetDateTime.of(1970, 1, 1, 0, 0, 0, 0, java.time.ZoneOffset.UTC) : dueFrom;
        OffsetDateTime to = dueTo == null
                ? OffsetDateTime.of(9999, 12, 31, 23, 59, 59, 0, java.time.ZoneOffset.UTC) : dueTo;
        // Filtering runs in SQL with a payment join fetch; no per-row payment lookup.
        return instalmentRepository.search(organizationId, subscriptionId, normalizedStatus, from, to).stream()
                .sorted(Comparator.comparing(PlatformSubscriptionManagerService::sequenceOf)
                        .thenComparing(instalment -> instalment.getId() == null ? "" : instalment.getId().toString()))
                .map(this::mapToInstalmentResponse)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformInstalmentResponse getInstalmentById(UUID instalmentId) {
        return instalmentRepository.findWithPaymentById(instalmentId)
                .map(this::mapToInstalmentResponse)
                .orElseThrow(() -> new IllegalArgumentException("Subscription instalment not found."));
    }

    private static int sequenceOf(SubscriptionInstalment instalment) {
        return instalment.getSequence() == null ? Integer.MAX_VALUE : instalment.getSequence();
    }

    private PlatformInstalmentResponse mapToInstalmentResponse(SubscriptionInstalment instalment) {
        Payment payment = instalment.getPayment();
        String status = instalment.getStatus() == null ? "" : instalment.getStatus().toUpperCase(Locale.ROOT);
        // Unpaid means no settlement timestamp. A PENDING row that the expiry
        // scheduler flipped to FAILED is still overdue and must remain visible.
        boolean unpaid = instalment.getPaidAt() == null && !"PAID".equals(status);
        boolean overdue = unpaid
                && ("PENDING".equals(status) || "FAILED".equals(status))
                && instalment.getDueDate() != null
                && instalment.getDueDate().isBefore(OffsetDateTime.now());
        return new PlatformInstalmentResponse(
                instalment.getId(),
                instalment.getSubscription() == null ? null : instalment.getSubscription().getId(),
                instalment.getSubscription() == null ? null : instalment.getSubscription().getOrganizationId(),
                instalment.getSequence(),
                instalment.getDueDate(),
                instalment.getAmount(),
                instalment.getCurrency(),
                instalment.getStatus(),
                instalment.getPaidAt(),
                payment == null ? null : payment.getId(),
                payment == null ? null : payment.getProviderReference(),
                payment == null ? null : payment.getStatus(),
                overdue);
    }

    private static String lifecycleAction(String currentStatus, String targetStatus) {
        if ("ACTIVE".equals(targetStatus) && "SUSPENDED".equals(currentStatus)) {
            return "SUBSCRIPTION_RESUMED";
        }
        return switch (targetStatus) {
            case "ACTIVE" -> "SUBSCRIPTION_ACTIVATED";
            case "SUSPENDED" -> "SUBSCRIPTION_SUSPENDED";
            case "CANCELLED" -> "SUBSCRIPTION_CANCELLED";
            default -> "SUBSCRIPTION_STATUS_CHANGED";
        };
    }

    private static String normalizeStatus(String status) {
        return status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
    }

    private PlatformSubscriptionResponse mapToResponse(Subscription sub) {
        return new PlatformSubscriptionResponse(
                sub.getId(),
                sub.getOrganizationId(),
                sub.getPlan() == null ? null : sub.getPlan().getId(),
                sub.getPlan() == null ? null : sub.getPlan().getName(),
                sub.getStatus(),
                sub.getStartDate(),
                sub.getEndDate(),
                Boolean.TRUE.equals(sub.getAutoRenew()),
                sub.getExternalSubscriptionId(),
                sub.getTrialStartedAt(),
                sub.getTrialEndsAt(),
                sub.getBillingArrangement(),
                sub.getInstalmentCount()
        );
    }
}
