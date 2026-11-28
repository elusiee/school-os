package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPaymentVerifyRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentEventResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentReconciliationResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformRevenueStatisticsResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionPaymentEvent;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionPaymentEventRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionSettlementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformPaymentManagerService {

    /** Only these non-sensitive fields are ever copied into an event response. */
    private static final Set<String> SAFE_EVENT_PAYLOAD_KEYS = Set.of(
            "kind", "organizationId", "planId", "durationMonths", "billingArrangement",
            "instalmentNumber", "message", "error", "subscriptionId");

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;
    private final SubscriptionSettlementService settlementService;

    @Autowired
    private PlatformAuditLogService auditLogService;

    @Autowired
    private SubscriptionPaymentEventRepository eventRepository;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformPaymentResponse> getAllPayments() {
        List<Payment> payments = adminEntityManager.createQuery(
                        "SELECT p FROM Payment p LEFT JOIN FETCH p.subscription ORDER BY p.createdAt DESC", Payment.class)
                .getResultList();

        List<PlatformPaymentResponse> responseList = new ArrayList<>();
        for (Payment p : payments) {
            responseList.add(mapToResponse(p));
        }
        return responseList;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformPaymentResponse getPaymentById(UUID paymentId) {
        Payment p = adminEntityManager.find(Payment.class, paymentId);
        if (p == null) throw new IllegalArgumentException("Target payment transaction not found.");
        return mapToResponse(p);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformPaymentResponse> getPaymentsByOrganizationId(UUID organizationId) {
        List<Payment> payments = adminEntityManager.createQuery(
                        "SELECT p FROM Payment p WHERE p.organizationId = :orgId ORDER BY p.createdAt DESC", Payment.class)
                .setParameter("orgId", organizationId)
                .getResultList();

        List<PlatformPaymentResponse> responseList = new ArrayList<>();
        for (Payment p : payments) {
            responseList.add(mapToResponse(p));
        }
        return responseList;
    }

    /** Declines a pending manual payment. No settlement is called and no subscription changes. */
    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPaymentResponse rejectPaymentManual(UUID paymentId,
                                                        com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPaymentRejectRequest request,
                                                        UUID actorAdminId) {
        Payment p = adminEntityManager.find(Payment.class, paymentId);
        if (p == null) throw new IllegalArgumentException("Target payment transaction not found.");
        if (!"PENDING".equalsIgnoreCase(p.getStatus())) {
            throw new IllegalArgumentException("Only pending payments can be rejected.");
        }
        Map<String, Object> metadata = p.getMetadata() == null
                ? new HashMap<>() : new HashMap<>(p.getMetadata());
        metadata.put("rejectionReason", request.reason());
        p.setMetadata(metadata);
        p.setStatus("FAILED");
        Payment updated = adminEntityManager.merge(p);
        auditLogService.record(actorAdminId, p.getOrganizationId(), null, "PAYMENT_REJECTED", "PAYMENT", paymentId,
                "Manual payment rejected", null, null,
                Map.of("reason", request.reason(), "status", "FAILED"));
        return mapToResponse(updated);
    }

    public PlatformPaymentResponse verifyPaymentManual(UUID paymentId, PlatformPaymentVerifyRequest request) {
        return verifyPaymentManual(paymentId, request, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPaymentResponse verifyPaymentManual(UUID paymentId, PlatformPaymentVerifyRequest request,
                                                       UUID actorAdminId) {
        Payment p = adminEntityManager.find(Payment.class, paymentId);
        if (p == null) throw new IllegalArgumentException("Target payment transaction not found.");
        UUID organizationId = p.getOrganizationId();

        try {
            String submittedReference = request.providerReference();
            String existingReference = p.getProviderReference();

            // Never silently re-point a payment at a different provider reference.
            if (existingReference != null && !existingReference.isBlank()
                    && !existingReference.equals(submittedReference)) {
                throw new IllegalArgumentException(
                        "Verification reference does not match the payment's original reference");
            }

            // Idempotency: an already successful payment is returned as-is, never re-settled.
            if ("SUCCESS".equalsIgnoreCase(p.getStatus())) {
                auditLogService.record(actorAdminId, organizationId, null, "PAYMENT_VERIFIED", "PAYMENT", paymentId,
                        "Manual verification skipped: payment already settled", null, null,
                        Map.of("status", "SUCCESS", "alreadySettled", true), true);
                return mapToResponse(p);
            }

            if ((existingReference == null || existingReference.isBlank())
                    && submittedReference != null && !submittedReference.isBlank()) {
                p.setProviderReference(submittedReference);
            }

            // Keep the payment PENDING until settlement verifies it and creates the
            // subscription. Setting SUCCESS first makes settlement treat it as
            // ALREADY_SETTLED and silently skip activation.
            Map<String, Object> updatedMetadata = p.getMetadata() == null
                    ? new HashMap<>()
                    : new HashMap<>(p.getMetadata());
            if (request.notes() != null && !request.notes().isBlank()) {
                updatedMetadata.put("manualVerificationNotes", request.notes());
            }
            p.setMetadata(updatedMetadata);

            Payment updated = adminEntityManager.merge(p);
            if (updated.getMetadata() != null && "SUBSCRIPTION".equalsIgnoreCase(
                    String.valueOf(updated.getMetadata().get("kind")))) {
                // Settle with the payment's REAL provider. Using a hard-coded "MANUAL"
                // here makes settlement look up (MANUAL, reference), find nothing and
                // record an IGNORED event, leaving the payment permanently PENDING.
                String providerCode = updated.getProvider() == null || updated.getProvider().isBlank()
                        ? "MANUAL" : updated.getProvider();
                settlementService.settle(providerCode, new WebhookPayload(
                        "manual.verify", updated.getProviderReference(), "success", Map.of()));
            }

            // Reload: settlement owns the real status transition. A settlement that
            // did not settle must never be reported as SUCCESS.
            Payment reloaded = adminEntityManager.find(Payment.class, paymentId);
            Payment result = reloaded == null ? updated : reloaded;
            auditLogService.record(actorAdminId, organizationId, null, "PAYMENT_VERIFIED", "PAYMENT", paymentId,
                    "Manual verification completed", null, null,
                    Map.of("status", result.getStatus() == null ? "UNKNOWN" : result.getStatus()), true);
            return mapToResponse(result);
        } catch (RuntimeException ex) {
            auditLogService.record(actorAdminId, organizationId, null, "PAYMENT_VERIFICATION_FAILED", "PAYMENT",
                    paymentId, "Manual verification failed", null, null,
                    Map.of("errorType", ex.getClass().getSimpleName()), false);
            throw ex;
        }
    }

    public PlatformPaymentResponse processRefundManual(UUID paymentId) {
        return processRefundManual(paymentId, null);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPaymentResponse processRefundManual(UUID paymentId, UUID actorAdminId) {
        Payment p = adminEntityManager.find(Payment.class, paymentId);
        if (p == null) throw new IllegalArgumentException("Target payment transaction not found.");
        UUID organizationId = p.getOrganizationId();
        try {
            if (!"SUCCESS".equalsIgnoreCase(p.getStatus())) {
                throw new IllegalArgumentException(
                        "Only successful transaction ledger items can be issued a refund.");
            }

            p.setStatus("REFUNDED");
            p.setUpdatedAt(OffsetDateTime.now());

            Payment updated = adminEntityManager.merge(p);
            auditLogService.record(actorAdminId, organizationId, null, "PAYMENT_REFUNDED", "PAYMENT", paymentId,
                    "Manual refund recorded", null, null, Map.of("status", "REFUNDED"), true);
            return mapToResponse(updated);
        } catch (RuntimeException ex) {
            auditLogService.record(actorAdminId, organizationId, null, "PAYMENT_REFUND_FAILED", "PAYMENT", paymentId,
                    "Manual refund failed", null, null,
                    Map.of("errorType", ex.getClass().getSimpleName()), false);
            throw ex;
        }
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformPaymentEventResponse> getPaymentEvents(String provider, String providerReference,
                                                                 String status, UUID organizationId,
                                                                 Boolean processed, Boolean unprocessed) {
        return eventRepository.findAll().stream()
                .filter(event -> provider == null || provider.isBlank()
                        || provider.equalsIgnoreCase(event.getProvider()))
                .filter(event -> providerReference == null || providerReference.isBlank()
                        || providerReference.equals(event.getProviderReference()))
                .filter(event -> status == null || status.isBlank()
                        || status.equalsIgnoreCase(event.getStatus()))
                .filter(event -> organizationId == null
                        || (event.getPayload() != null
                        && organizationId.equals(event.getPayload().get("organizationId")))
                        || (event.getPayload() != null
                        && organizationId.toString().equals(safeString(event.getPayload().get("organizationId")))))
                .filter(event -> processed == null
                        || (event.getProcessedAt() != null) == processed)
                .filter(event -> unprocessed == null
                        || (event.getProcessedAt() == null) == unprocessed)
                .sorted((left, right) -> {
                    OffsetDateTime leftAt = left.getCreatedAt();
                    OffsetDateTime rightAt = right.getCreatedAt();
                    if (leftAt == null && rightAt == null) return 0;
                    if (leftAt == null) return 1;
                    if (rightAt == null) return -1;
                    return rightAt.compareTo(leftAt);
                })
                .map(this::mapToEventResponse)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformPaymentEventResponse getPaymentEventById(UUID eventId) {
        return eventRepository.findById(eventId)
                .map(this::mapToEventResponse)
                .orElseThrow(() -> new IllegalArgumentException("Payment event not found."));
    }

    /**
     * Read-only investigation view. Replaying/retrying webhook events is deliberately
     * not implemented: re-sending provider events from here would bypass provider
     * verification and could duplicate settlement.
     */
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformPaymentReconciliationResponse> getPaymentReconciliation() {
        List<Payment> payments = adminEntityManager.createQuery(
                        "SELECT p FROM Payment p WHERE p.status IN ('PENDING', 'FAILED') ORDER BY p.createdAt DESC",
                        Payment.class)
                .getResultList();

        List<PlatformPaymentReconciliationResponse> result = new ArrayList<>();
        for (Payment payment : payments) {
            List<SubscriptionPaymentEvent> events = payment.getProvider() == null
                    || payment.getProviderReference() == null
                    ? List.of()
                    : eventRepository.findByProviderAndProviderReferenceOrderByCreatedAtDesc(
                            payment.getProvider(), payment.getProviderReference());
            SubscriptionPaymentEvent latest = events.isEmpty() ? null : events.get(0);
            result.add(new PlatformPaymentReconciliationResponse(
                    payment.getId(),
                    payment.getOrganizationId(),
                    payment.getSubscription() == null ? null : payment.getSubscription().getId(),
                    payment.getAmount(),
                    payment.getCurrency(),
                    payment.getStatus(),
                    payment.getProvider(),
                    payment.getProviderReference(),
                    latest == null ? null : latest.getStatus(),
                    latest == null ? null : latest.getProcessedAt(),
                    reconciliationReason(payment.getStatus(), latest),
                    payment.getCreatedAt()));
        }
        return result;
    }

    private static String reconciliationReason(String paymentStatus, SubscriptionPaymentEvent latest) {
        if ("FAILED".equalsIgnoreCase(paymentStatus)) {
            return latest != null && "FAILED".equalsIgnoreCase(latest.getStatus())
                    ? "Provider event reported a failed verification; manual review required."
                    : "Payment is marked FAILED without a matching provider failure event.";
        }
        if (latest == null) {
            return "No provider event has been recorded for this pending payment.";
        }
        if ("SUCCESS".equalsIgnoreCase(latest.getStatus())) {
            return "Latest provider event succeeded but the payment ledger is still PENDING.";
        }
        if ("IGNORED".equalsIgnoreCase(latest.getStatus())) {
            return "Provider event was ignored as a non-subscription payment.";
        }
        return "Payment remains pending while the latest provider event is " + latest.getStatus() + ".";
    }

    private PlatformPaymentEventResponse mapToEventResponse(SubscriptionPaymentEvent event) {
        Map<String, Object> payload = event.getPayload();
        String processingInfo = null;
        if (payload != null) {
            String message = safeString(payload.get("message"));
            String error = safeString(payload.get("error"));
            processingInfo = error != null ? error : message;
        }
        return new PlatformPaymentEventResponse(
                event.getId(),
                event.getProvider(),
                event.getProviderReference(),
                event.getStatus(),
                event.getProcessedAt(),
                event.getCreatedAt(),
                processingInfo,
                sanitizePayload(payload));
    }

    /** Explicit allowlist: unknown, nested and credential-like fields are dropped. */
    public static Map<String, Object> sanitizePayload(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> safe = new LinkedHashMap<>();
        for (String key : SAFE_EVENT_PAYLOAD_KEYS) {
            if (!payload.containsKey(key)) {
                continue;
            }
            Object value = payload.get(key);
            if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) {
                safe.put(key, value);
            } else if (value instanceof UUID uuid) {
                safe.put(key, uuid.toString());
            }
            // Maps, lists, byte arrays and every other structure are deliberately dropped.
        }
        return safe;
    }

    private static String safeString(Object value) {
        return value instanceof String text && !text.isBlank() ? text : null;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    @SuppressWarnings("unchecked")
    public PlatformRevenueStatisticsResponse getRevenueStatistics() {
        OffsetDateTime firstDayOfMonth = OffsetDateTime.now().withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);

        BigDecimal totalLifetime = (BigDecimal) adminEntityManager.createQuery(
                        "SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.status = 'SUCCESS'")
                .getSingleResult();

        BigDecimal revenueMtd = (BigDecimal) adminEntityManager.createQuery(
                        "SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.status = 'SUCCESS' AND p.paidAt >= :start")
                .setParameter("start", firstDayOfMonth)
                .getSingleResult();

        long successCount = ((Number) adminEntityManager.createQuery(
                "SELECT COUNT(p) FROM Payment p WHERE p.status = 'SUCCESS'").getSingleResult()).longValue();

        long pendingCount = ((Number) adminEntityManager.createQuery(
                "SELECT COUNT(p) FROM Payment p WHERE p.status = 'PENDING'").getSingleResult()).longValue();

        long refundedCount = ((Number) adminEntityManager.createQuery(
                "SELECT COUNT(p) FROM Payment p WHERE p.status = 'REFUNDED'").getSingleResult()).longValue();

        // Dynamically break down performance trends by target currencies
        List<Object[]> currencyRows = adminEntityManager.createQuery(
                        "SELECT p.currency, COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.status = 'SUCCESS' GROUP BY p.currency")
                .getResultList();

        Map<String, BigDecimal> currencyMap = new HashMap<>();
        for (Object[] row : currencyRows) {
            currencyMap.put((String) row[0], (BigDecimal) row[1]);
        }

        return new PlatformRevenueStatisticsResponse(totalLifetime, revenueMtd, successCount, pendingCount, refundedCount, currencyMap);
    }

    private PlatformPaymentResponse mapToResponse(Payment p) {
        return new PlatformPaymentResponse(
                p.getId(),
                p.getOrganizationId(),
                p.getSubscription() != null ? p.getSubscription().getId() : null,
                p.getAmount(),
                p.getCurrency(),
                p.getStatus(),
                p.getProvider(),
                p.getProviderReference(),
                p.getPaymentMethod(),
                p.getPaidAt(),
                p.getMetadata(),
                p.getCreatedAt()
        );
    }
}
