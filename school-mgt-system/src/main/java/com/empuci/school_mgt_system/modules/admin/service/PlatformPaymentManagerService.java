package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPaymentVerifyRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformRevenueStatisticsResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionSettlementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformPaymentManagerService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;
    private final SubscriptionSettlementService settlementService;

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

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPaymentResponse verifyPaymentManual(UUID paymentId, PlatformPaymentVerifyRequest request) {
        Payment p = adminEntityManager.find(Payment.class, paymentId);
        if (p == null) throw new IllegalArgumentException("Target payment transaction not found.");

        if ("SUCCESS".equalsIgnoreCase(p.getStatus())) {
            throw new IllegalStateException("Payment transaction has already been processed successfully.");
        }

        p.setStatus("SUCCESS");
        p.setProviderReference(request.providerReference());
        p.setPaidAt(OffsetDateTime.now());

        // Append operational manual override markers to JSON metadata.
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
            settlementService.settle("MANUAL", new WebhookPayload(
                    "manual.verify", updated.getProviderReference(), "success", Map.of()));
        }
        return mapToResponse(updated);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPaymentResponse processRefundManual(UUID paymentId) {
        Payment p = adminEntityManager.find(Payment.class, paymentId);
        if (p == null) throw new IllegalArgumentException("Target payment transaction not found.");

        if (!"SUCCESS".equalsIgnoreCase(p.getStatus())) {
            throw new IllegalStateException("Only successful transaction ledger items can be issued a refund.");
        }

        p.setStatus("REFUNDED");
        p.setUpdatedAt(OffsetDateTime.now());

        Payment updated = adminEntityManager.merge(p);
        return mapToResponse(updated);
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
