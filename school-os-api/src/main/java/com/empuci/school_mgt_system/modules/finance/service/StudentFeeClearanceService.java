package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.common.exception.ReportCardFeeRestrictedException;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.finance.dto.response.PaymentInstructionsResponse;
import com.empuci.school_mgt_system.modules.finance.dto.response.StudentFeeClearanceResponse;
import com.empuci.school_mgt_system.modules.finance.entity.FeeStructure;
import com.empuci.school_mgt_system.modules.finance.entity.StudentBill;
import com.empuci.school_mgt_system.modules.finance.repository.StudentBillRepository;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardFeePolicyResponse;
import com.empuci.school_mgt_system.modules.grading.service.ReportCardFeePolicyService;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

/**
 * Evaluates a student's authoritative {@link StudentBill} ledger across academic sessions against
 * the school's {@link ReportCardFeePolicyService} rules.
 *
 * <p>School-fee obligations follow three mutually exclusive payment states:
 * {@code PAID} (balance cleared), {@code PARTIALLY_PAID} (some verified payment recorded, governed
 * by Setting A), and {@code UNPAID} (zero verified payment recorded, governed by Setting B).
 * Non-school fees ({@code OTHER_FEES}) are evaluated independently by Setting C. Cancelled,
 * voided, waived, and already settled bills are excluded from outstanding restriction checks.</p>
 */
@Service
@RequiredArgsConstructor
public class StudentFeeClearanceService {

    public static final String CATEGORY_SCHOOL_FEES = "SCHOOL_FEES";
    public static final String CATEGORY_OTHER_FEES = "OTHER_FEES";

    private static final Set<String> EXCLUDED_STATUSES = Set.of(
            "CANCELLED", "CANCELED", "VOID", "VOIDED", "WAIVED", "FULLY_WAIVED"
    );

    private static final Set<String> SETTLED_STATUSES = Set.of(
            "PAID", "SETTLED"
    );

    private final StudentBillRepository billRepository;
    private final ReportCardFeePolicyService policyService;
    private final SchoolPaymentSettingsService paymentSettingsService;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public StudentFeeClearanceResponse evaluate(StudentProfile student, Term term) {
        UUID orgId = student.getOrganization() != null ? student.getOrganization().getId() : null;
        ReportCardFeePolicyResponse policy = policyService.getPolicy(orgId);
        return evaluateWithPolicy(student, term, policy, null);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public StudentFeeClearanceResponse evaluate(
            StudentProfile student,
            Term term,
            ReportCardFeePolicyResponse policy,
            Boolean paymentActionAvailableOverride) {
        return evaluateWithPolicy(student, term, policy, paymentActionAvailableOverride);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public void assertParentCanViewReportCard(StudentProfile student, Term term) {
        StudentFeeClearanceResponse decision = evaluate(student, term);
        if (!decision.canViewReportCard()) {
            throw new ReportCardFeeRestrictedException(decision);
        }
    }

    private StudentFeeClearanceResponse evaluateWithPolicy(
            StudentProfile student,
            Term term,
            ReportCardFeePolicyResponse policy,
            Boolean paymentActionAvailableOverride) {
        UUID orgId = student.getOrganization() != null ? student.getOrganization().getId() : null;
        List<StudentBill> allBills = billRepository.findByStudentProfileId(student.getId());

        CategoryTotals schoolOutstanding = new CategoryTotals(CATEGORY_SCHOOL_FEES);
        CategoryTotals otherOutstanding = new CategoryTotals(CATEGORY_OTHER_FEES);
        int validSettledCount = 0;

        for (StudentBill bill : allBills) {
            if (bill == null) continue;
            if (!belongsToOrganization(bill, orgId)) continue;

            String status = normalizeStatus(bill.getStatus());
            if (EXCLUDED_STATUSES.contains(status)) {
                continue;
            }

            BigDecimal total = nonNegative(bill.getTotalAmount());
            BigDecimal paid = nonNegative(bill.getAmountPaid());
            BigDecimal balance = bill.getBalanceDue() != null
                    ? nonNegative(bill.getBalanceDue())
                    : nonNegative(total.subtract(paid));

            if (total.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            if (SETTLED_STATUSES.contains(status) || balance.compareTo(BigDecimal.ZERO) <= 0) {
                validSettledCount++;
                continue;
            }

            String category = normalizeCategory(bill.getFeeStructure());
            if (CATEGORY_OTHER_FEES.equals(category)) {
                otherOutstanding.add(bill, total, paid, balance);
            } else {
                schoolOutstanding.add(bill, total, paid, balance);
            }
        }

        String schoolStatus = resolveCategoryPaymentStatus(schoolOutstanding, validSettledCount > 0);
        String otherStatus = resolveCategoryPaymentStatus(otherOutstanding, validSettledCount > 0);

        boolean schoolRestricted = false;
        String schoolReason = null;
        if ("PARTIALLY_PAID".equals(schoolStatus) && !policy.allowPartPaymentAccess()) {
            schoolRestricted = true;
            schoolReason = "school-fee payments have only been partially settled, and your school requires full school-fee clearance before report cards can be viewed.";
        } else if ("UNPAID".equals(schoolStatus) && !policy.allowOwingSchoolFees()) {
            schoolRestricted = true;
            schoolReason = "there are unpaid school fees associated with this student.";
        }

        boolean otherRestricted = false;
        String otherReason = null;
        if (otherOutstanding.balanceDue.compareTo(BigDecimal.ZERO) > 0 && !policy.allowOwingOtherFees()) {
            otherRestricted = true;
            otherReason = "there are outstanding other fee obligations associated with this student.";
        }

        boolean allowed = !schoolRestricted && !otherRestricted;

        List<String> blockingCategories = new ArrayList<>();
        List<StudentFeeClearanceResponse.BlockingBillSummary> blockingBills = new ArrayList<>();
        BigDecimal displayTotal = BigDecimal.ZERO;
        BigDecimal displayPaid = BigDecimal.ZERO;
        BigDecimal displayBalance = BigDecimal.ZERO;

        if (!allowed) {
            if (schoolRestricted) {
                blockingCategories.add(CATEGORY_SCHOOL_FEES);
                displayTotal = displayTotal.add(schoolOutstanding.totalAmount);
                displayPaid = displayPaid.add(schoolOutstanding.amountPaid);
                displayBalance = displayBalance.add(schoolOutstanding.balanceDue);
                blockingBills.addAll(schoolOutstanding.toSummaries());
            }
            if (otherRestricted) {
                blockingCategories.add(CATEGORY_OTHER_FEES);
                displayTotal = displayTotal.add(otherOutstanding.totalAmount);
                displayPaid = displayPaid.add(otherOutstanding.amountPaid);
                displayBalance = displayBalance.add(otherOutstanding.balanceDue);
                blockingBills.addAll(otherOutstanding.toSummaries());
            }
        } else {
            if (schoolOutstanding.hasBills()) {
                blockingCategories.add(CATEGORY_SCHOOL_FEES);
                displayTotal = displayTotal.add(schoolOutstanding.totalAmount);
                displayPaid = displayPaid.add(schoolOutstanding.amountPaid);
                displayBalance = displayBalance.add(schoolOutstanding.balanceDue);
            }
            if (otherOutstanding.hasBills()) {
                blockingCategories.add(CATEGORY_OTHER_FEES);
                displayTotal = displayTotal.add(otherOutstanding.totalAmount);
                displayPaid = displayPaid.add(otherOutstanding.amountPaid);
                displayBalance = displayBalance.add(otherOutstanding.balanceDue);
            }
        }

        List<StudentFeeClearanceResponse.CategoryBreakdown> breakdowns = new ArrayList<>();
        if (schoolOutstanding.hasBills()) {
            breakdowns.add(new StudentFeeClearanceResponse.CategoryBreakdown(
                    CATEGORY_SCHOOL_FEES,
                    schoolOutstanding.totalAmount,
                    schoolOutstanding.amountPaid,
                    schoolOutstanding.balanceDue,
                    schoolStatus,
                    schoolRestricted
            ));
        }
        if (otherOutstanding.hasBills()) {
            breakdowns.add(new StudentFeeClearanceResponse.CategoryBreakdown(
                    CATEGORY_OTHER_FEES,
                    otherOutstanding.totalAmount,
                    otherOutstanding.amountPaid,
                    otherOutstanding.balanceDue,
                    otherStatus,
                    otherRestricted
            ));
        }

        String overallStatus = resolveOverallStatus(
                schoolOutstanding, otherOutstanding, validSettledCount > 0, displayPaid, displayBalance);
        String restrictionReason = buildRestrictionReason(schoolRestricted, schoolReason, otherRestricted, otherReason);
        boolean paymentActionAvailable = !blockingBills.isEmpty() && isPaymentActionAvailable(orgId, paymentActionAvailableOverride);

        AcademicSession session = term != null ? term.getAcademicSession() : null;
        String studentName = ((student.getFirstName() != null ? student.getFirstName() : "") + " "
                + (student.getLastName() != null ? student.getLastName() : "")).trim();

        return new StudentFeeClearanceResponse(
                allowed,
                allowed ? "ALLOWED" : "RESTRICTED",
                restrictionReason,
                student.getId(),
                studentName,
                student.getAdmissionNumber(),
                session != null ? session.getId() : null,
                session != null ? session.getName() : null,
                term != null ? term.getId() : null,
                term != null ? term.getName() : null,
                overallStatus,
                displayTotal,
                displayPaid,
                displayBalance,
                List.copyOf(blockingCategories),
                List.copyOf(breakdowns),
                List.copyOf(blockingBills),
                paymentActionAvailable
        );
    }

    private boolean isPaymentActionAvailable(UUID orgId, Boolean override) {
        if (override != null) return override;
        if (orgId == null) return false;
        PaymentInstructionsResponse instructions = paymentSettingsService.instructions(orgId);
        return instructions != null && (instructions.manualPaymentEnabled() || instructions.onlineCheckoutEnabled());
    }

    private static boolean belongsToOrganization(StudentBill bill, UUID orgId) {
        if (orgId == null) return true;
        if (bill.getFeeStructure() != null && bill.getFeeStructure().getOrganization() != null) {
            return orgId.equals(bill.getFeeStructure().getOrganization().getId());
        }
        if (bill.getStudentProfile() != null && bill.getStudentProfile().getOrganization() != null) {
            return orgId.equals(bill.getStudentProfile().getOrganization().getId());
        }
        return true;
    }

    private static String resolveCategoryPaymentStatus(CategoryTotals totals, boolean hasAnySettledBills) {
        if (!totals.hasBills()) {
            return hasAnySettledBills ? "PAID" : "NONE";
        }
        if (totals.balanceDue.compareTo(BigDecimal.ZERO) <= 0) {
            return "PAID";
        }
        return totals.amountPaid.compareTo(BigDecimal.ZERO) > 0 ? "PARTIALLY_PAID" : "UNPAID";
    }

    private static String resolveOverallStatus(
            CategoryTotals school,
            CategoryTotals other,
            boolean hasAnySettledBills,
            BigDecimal displayPaid,
            BigDecimal displayBalance) {
        if (!school.hasBills() && !other.hasBills()) {
            return hasAnySettledBills ? "PAID" : "NONE";
        }
        if (displayBalance.compareTo(BigDecimal.ZERO) <= 0) {
            return "PAID";
        }
        return displayPaid.compareTo(BigDecimal.ZERO) > 0 ? "PARTIALLY_PAID" : "UNPAID";
    }

    private static String buildRestrictionReason(
            boolean schoolRestricted,
            String schoolReason,
            boolean otherRestricted,
            String otherReason) {
        if (!schoolRestricted && !otherRestricted) {
            return null;
        }
        if (schoolRestricted && otherRestricted) {
            return "Your child's academic report is ready, but access is currently restricted because there are outstanding school fees and other applicable fees associated with this student.";
        }
        String detail = schoolRestricted ? schoolReason : otherReason;
        return "Your child's academic report is ready, but access is currently restricted because " + detail;
    }

    private static String normalizeCategory(FeeStructure fee) {
        if (fee != null && CATEGORY_OTHER_FEES.equalsIgnoreCase(fee.getFeeCategory())) {
            return CATEGORY_OTHER_FEES;
        }
        return CATEGORY_SCHOOL_FEES;
    }

    private static String normalizeStatus(String status) {
        return status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return value;
    }

    private static final class CategoryTotals {
        private final String category;
        private final List<StudentBill> bills = new ArrayList<>();
        private BigDecimal totalAmount = BigDecimal.ZERO;
        private BigDecimal amountPaid = BigDecimal.ZERO;
        private BigDecimal balanceDue = BigDecimal.ZERO;

        private CategoryTotals(String category) {
            this.category = category;
        }

        private void add(StudentBill bill, BigDecimal total, BigDecimal paid, BigDecimal balance) {
            bills.add(bill);
            totalAmount = totalAmount.add(total);
            amountPaid = amountPaid.add(paid);
            balanceDue = balanceDue.add(balance);
        }

        private boolean hasBills() {
            return !bills.isEmpty();
        }

        private List<StudentFeeClearanceResponse.BlockingBillSummary> toSummaries() {
            return bills.stream().map(b -> {
                FeeStructure fee = b.getFeeStructure();
                String feeName = fee != null ? fee.getName() : "Fee obligation";
                String sessionName = fee != null && fee.getAcademicSession() != null
                        ? fee.getAcademicSession().getName() : null;
                String termName = fee != null && fee.getTerm() != null
                        ? fee.getTerm().getName() : null;
                return new StudentFeeClearanceResponse.BlockingBillSummary(
                        b.getId(),
                        fee != null ? fee.getId() : null,
                        feeName,
                        category,
                        sessionName,
                        termName,
                        nonNegative(b.getTotalAmount()),
                        nonNegative(b.getAmountPaid()),
                        b.getBalanceDue() != null ? nonNegative(b.getBalanceDue()) : nonNegative(nonNegative(b.getTotalAmount()).subtract(nonNegative(b.getAmountPaid()))),
                        b.getStatus()
                );
            }).toList();
        }
    }
}
