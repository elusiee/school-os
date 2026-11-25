package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.finance.dto.*;
import com.empuci.school_mgt_system.modules.finance.entity.*;
import com.empuci.school_mgt_system.modules.finance.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FinanceOperationsService {
    private final TransactionRepository transactions;
    private final PaymentAdjustmentRepository adjustments;
    private final ManualPaymentAuditRepository manualAudits;
    private final StudentProfileRepository students;
    private final UserRepository users;
    private final SecurityContextHelper security;
    private final AuditService audit;
    private final AuthorizationService authorizationService;

    @Transactional
    public PaymentResponse record(PaymentRecordRequest request) {
        UUID orgId = tenant();
        UUID branchId = branch();
        StudentProfile student = students.findByIdAndBranchId(request.studentProfileId(), branch())
                .orElseThrow(() -> notFound("Student not found in active branch"));
        User actor = actor();
        // Resource-scoped bookkeepers may only record payments for students in their granted
        // class sections / student grant. Unrestricted (org-wide or branch-wide) users pass through.
        requireStudentResourceAccess(student, actor.getId(), "PAYMENT_RECORD");
        String reference = request.paymentReference() == null || request.paymentReference().isBlank()
                ? "MANUAL-" + UUID.randomUUID() : request.paymentReference().trim();
        if (transactions.findByPaymentReference(reference).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment reference already exists");
        }
        Transaction tx = Transaction.builder().organization(student.getOrganization()).branch(student.getBranch())
                .studentProfile(student).amount(request.amount()).paymentMethod(request.paymentMethod())
                .paymentReference(reference).paidBy(actor.getId()).status(TransactionStatus.MANUALLY_VERIFIED)
                .verifiedAt(Instant.now()).createdAt(Instant.now()).build();
        Transaction saved = transactions.save(tx);
        manualAudits.save(ManualPaymentAudit.builder().transaction(saved).accountant(actor)
                .note(request.note() == null || request.note().isBlank() ? "Manual payment recorded" : request.note().trim())
                .build());
        PaymentResponse response = toResponse(saved);
        audit.record(actor, "CREATE", "PAYMENT", saved.getId(), "Manual payment recorded");
        return response;
    }

    @Transactional
    public PaymentResponse reverse(UUID transactionId, PaymentAdjustmentRequest request) {
        return adjust(transactionId, request, PaymentAdjustment.AdjustmentType.REVERSAL);
    }

    @Transactional
    public PaymentResponse refund(UUID transactionId, PaymentAdjustmentRequest request) {
        return adjust(transactionId, request, PaymentAdjustment.AdjustmentType.REFUND);
    }

    @Transactional(readOnly = true)
    public FinancialReportResponse report() {
        UUID branchId = BranchContext.getBranchId();
        UUID orgId = tenant();
        UUID userId = security.getAuthenticatedUserId();
        // The endpoint is guarded by FINANCIAL_REPORT_VIEW; PAYMENT_VIEW grants are unioned as well
        // because they govern the same transaction rows on the payments screen.
        ResourceAccess sectionAccess = merge(
                resourceAccess(userId, orgId, branchId, "FINANCIAL_REPORT_VIEW", ResourceType.CLASS_SECTION),
                resourceAccess(userId, orgId, branchId, "PAYMENT_VIEW", ResourceType.CLASS_SECTION));
        ResourceAccess studentAccess = merge(
                resourceAccess(userId, orgId, branchId, "FINANCIAL_REPORT_VIEW", ResourceType.STUDENT),
                resourceAccess(userId, orgId, branchId, "PAYMENT_VIEW", ResourceType.STUDENT));
        boolean unrestricted = sectionAccess.unrestricted() || studentAccess.unrestricted();

        List<Transaction> rows = transactions.findOrganizationWideTransactionsLog().stream()
                .filter(t -> branchId == null || (t.getBranch() != null && branchId.equals(t.getBranch().getId())))
                .filter(t -> unrestricted || transactionAllowed(t, userId, orgId, branchId, sectionAccess, studentAccess))
                .toList();
        BigDecimal total = rows.stream()
                .filter(t -> t.getStatus() == TransactionStatus.SUCCESSFUL || t.getStatus() == TransactionStatus.MANUALLY_VERIFIED)
                .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<PaymentAdjustment> adjustmentRows = (branchId == null
                ? adjustments.findAll().stream().filter(a -> orgId.equals(a.getOrganization().getId())).toList()
                : adjustments.findByOrganizationIdAndBranchId(orgId, branchId)).stream()
                .filter(a -> unrestricted || (a.getTransaction() != null
                        && transactionAllowed(a.getTransaction(), userId, orgId, branchId, sectionAccess, studentAccess)))
                .toList();
        BigDecimal adjusted = adjustmentRows.stream()
                .map(PaymentAdjustment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new FinancialReportResponse(branchId, rows.size(), total, adjusted, Instant.now());
    }

    private PaymentResponse adjust(UUID transactionId, PaymentAdjustmentRequest request,
                                   PaymentAdjustment.AdjustmentType type) {
        Transaction tx = transactions.findById(transactionId)
                .filter(t -> tenant().equals(t.getOrganization().getId()) && branch().equals(t.getBranch().getId()))
                .orElseThrow(() -> notFound("Payment not found"));
        User actor = actor();
        // Same CLASS_SECTION / STUDENT gate as manual verification, unioned with the operation's
        // own permission so a role granted only PAYMENT_REVERSE / PAYMENT_REFUND still works.
        String operationPermission = type == PaymentAdjustment.AdjustmentType.REFUND
                ? "PAYMENT_REFUND" : "PAYMENT_REVERSE";
        requireStudentResourceAccess(tx.getStudentProfile(), actor.getId(),
                "PAYMENT_UPDATE", operationPermission);
        BigDecimal existingAdjustments = adjustments.findByTransactionId(tx.getId()).stream()
                .map(PaymentAdjustment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (existingAdjustments.add(request.amount()).compareTo(tx.getAmount()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cumulative adjustments exceed payment amount");
        }
        if (adjustments.existsByTransactionIdAndType(tx.getId(), type)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment already has this adjustment");
        }
        PaymentAdjustment adjustment = adjustments.save(PaymentAdjustment.builder().organization(tx.getOrganization()).branch(tx.getBranch())
                .transaction(tx).createdBy(actor).type(type).amount(request.amount()).reason(request.reason()).build());
        audit.record(adjustment.getCreatedBy(), type.name(), "PAYMENT", tx.getId(), "Payment adjustment recorded");
        return toResponse(tx);
    }

    /**
     * Mirrors FinanceService.requireStudentResourceAccess: a caller passes when their permission
     * assignment is unrestricted (ORGANIZATION / unscoped BRANCH) or when their CLASS_SECTION or
     * STUDENT grant contains this student. Permission code is chosen by the caller so record and
     * reverse/refund can be gated independently.
     */
    private void requireStudentResourceAccess(StudentProfile student, UUID userId, String... permissions) {
        UUID orgId = tenant();
        UUID branchId = branch();
        if (student == null || student.getOrganization() == null
                || !orgId.equals(student.getOrganization().getId())
                || student.getBranch() == null || !branchId.equals(student.getBranch().getId())) {
            throw notFound("Student not found");
        }
        ResourceAccess sectionAccess = new ResourceAccess(false, Set.of());
        ResourceAccess studentAccess = new ResourceAccess(false, Set.of());
        for (String permission : permissions) {
            sectionAccess = merge(sectionAccess,
                    resourceAccess(userId, orgId, branchId, permission, ResourceType.CLASS_SECTION));
            studentAccess = merge(studentAccess,
                    resourceAccess(userId, orgId, branchId, permission, ResourceType.STUDENT));
        }
        UUID sectionId = student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getId();
        boolean sectionAllowed = sectionAccess.unrestricted() || (sectionId != null
                && sectionAccess.resourceIds().contains(sectionId));
        boolean studentAllowed = studentAccess.unrestricted()
                || studentAccess.resourceIds().contains(student.getId());
        if (!sectionAllowed && !studentAllowed) throw notFound("Student not found");
    }

    /** Returns an empty (fail-closed) access object when the authorization service is unavailable. */
    private ResourceAccess resourceAccess(UUID userId, UUID orgId, UUID branchId, String permission, ResourceType type) {
        ResourceAccess access = authorizationService.getAccessibleResourceIds(userId, orgId, branchId, permission, type);
        return access == null ? new ResourceAccess(false, Set.of()) : access;
    }

    private static ResourceAccess merge(ResourceAccess first, ResourceAccess second) {
        Set<UUID> ids = new HashSet<>(first.resourceIds());
        ids.addAll(second.resourceIds());
        return new ResourceAccess(first.unrestricted() || second.unrestricted(), ids);
    }

    /** A transaction (and its adjustments/bills) is visible only for an allowed student or section. */
    private boolean transactionAllowed(Transaction tx, UUID userId, UUID orgId, UUID branchId,
                                       ResourceAccess sectionAccess, ResourceAccess studentAccess) {
        StudentProfile student = tx.getStudentProfile();
        if (student == null) return false;
        if (studentAccess.resourceIds().contains(student.getId())) return true;
        if (hasReportResourceAccess(userId, orgId, branchId, ResourceType.STUDENT, student.getId())) return true;
        if (student.getCurrentClassSection() == null) return false;
        UUID sectionId = student.getCurrentClassSection().getId();
        return sectionAccess.resourceIds().contains(sectionId)
                || hasReportResourceAccess(userId, orgId, branchId, ResourceType.CLASS_SECTION, sectionId);
    }

    private boolean hasReportResourceAccess(UUID userId, UUID orgId, UUID branchId, ResourceType type, UUID resourceId) {
        for (String permission : new String[]{"FINANCIAL_REPORT_VIEW", "PAYMENT_VIEW"}) {
            if (authorizationService.hasResourceAccess(userId, orgId, branchId, permission, type, resourceId)) {
                return true;
            }
        }
        return false;
    }

    private User actor() {
        return users.findById(security.getAuthenticatedUserId())
                .filter(u -> tenant().equals(u.getOrganization().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }
    private UUID tenant() {
        UUID id = TenantContext.getOrganizationId();
        if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        return id;
    }
    private UUID branch() {
        UUID id = BranchContext.getBranchId();
        if (id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Active branch is required");
        return id;
    }
    private ResponseStatusException notFound(String message) { return new ResponseStatusException(HttpStatus.NOT_FOUND, message); }
    private PaymentResponse toResponse(Transaction tx) {
        return new PaymentResponse(tx.getId(), tx.getStudentProfile().getId(), tx.getBranch().getId(),
                tx.getAmount(), tx.getPaymentMethod(), tx.getPaymentReference(), tx.getStatus(), tx.getCreatedAt());
    }
}
