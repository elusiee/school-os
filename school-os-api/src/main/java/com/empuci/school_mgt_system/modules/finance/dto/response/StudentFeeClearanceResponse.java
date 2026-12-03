package com.empuci.school_mgt_system.modules.finance.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Structured parent-facing decision explaining whether fee clearance allows report-card access. */
public record StudentFeeClearanceResponse(
        boolean canViewReportCard,
        String accessStatus,
        String restrictionReason,
        UUID studentProfileId,
        String studentName,
        String admissionNumber,
        UUID academicSessionId,
        String academicSessionName,
        UUID termId,
        String termName,
        String paymentStatus,
        BigDecimal totalApplicableFee,
        BigDecimal amountPaid,
        BigDecimal outstandingBalance,
        List<String> applicableFeeCategories,
        List<CategoryBreakdown> categoryBreakdowns,
        List<BlockingBillSummary> blockingObligations,
        boolean paymentActionAvailable
) {
    public record CategoryBreakdown(
            String feeCategory,
            BigDecimal totalAmount,
            BigDecimal amountPaid,
            BigDecimal balanceDue,
            String paymentStatus,
            boolean restricting
    ) {}

    public record BlockingBillSummary(
            UUID billId,
            UUID feeStructureId,
            String feeName,
            String feeCategory,
            String academicSessionName,
            String termName,
            BigDecimal totalAmount,
            BigDecimal amountPaid,
            BigDecimal balanceDue,
            String status
    ) {}
}
