package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.finance.dto.*;
import com.empuci.school_mgt_system.modules.finance.entity.*;
import com.empuci.school_mgt_system.modules.finance.repository.*;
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
import java.util.List;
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

    @Transactional
    public PaymentResponse record(PaymentRecordRequest request) {
        UUID orgId = tenant();
        UUID branchId = branch();
        StudentProfile student = students.findByIdAndBranchId(request.studentProfileId(), branch())
                .orElseThrow(() -> notFound("Student not found in active branch"));
        User actor = actor();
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
        List<Transaction> rows = transactions.findOrganizationWideTransactionsLog().stream()
                .filter(t -> branchId == null || branchId.equals(t.getBranch().getId())).toList();
        BigDecimal total = rows.stream()
                .filter(t -> t.getStatus() == TransactionStatus.SUCCESSFUL || t.getStatus() == TransactionStatus.MANUALLY_VERIFIED)
                .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<PaymentAdjustment> adjustmentRows = branchId == null
                ? adjustments.findAll().stream().filter(a -> tenant().equals(a.getOrganization().getId())).toList()
                : adjustments.findByOrganizationIdAndBranchId(tenant(), branchId);
        BigDecimal adjusted = adjustmentRows.stream()
                .map(PaymentAdjustment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new FinancialReportResponse(branchId, rows.size(), total, adjusted, Instant.now());
    }

    private PaymentResponse adjust(UUID transactionId, PaymentAdjustmentRequest request,
                                   PaymentAdjustment.AdjustmentType type) {
        Transaction tx = transactions.findById(transactionId)
                .filter(t -> tenant().equals(t.getOrganization().getId()) && branch().equals(t.getBranch().getId()))
                .orElseThrow(() -> notFound("Payment not found"));
        BigDecimal existingAdjustments = adjustments.findByTransactionId(tx.getId()).stream()
                .map(PaymentAdjustment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (existingAdjustments.add(request.amount()).compareTo(tx.getAmount()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cumulative adjustments exceed payment amount");
        }
        if (adjustments.existsByTransactionIdAndType(tx.getId(), type)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment already has this adjustment");
        }
        PaymentAdjustment adjustment = adjustments.save(PaymentAdjustment.builder().organization(tx.getOrganization()).branch(tx.getBranch())
                .transaction(tx).createdBy(actor()).type(type).amount(request.amount()).reason(request.reason()).build());
        audit.record(adjustment.getCreatedBy(), type.name(), "PAYMENT", tx.getId(), "Payment adjustment recorded");
        return toResponse(tx);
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
