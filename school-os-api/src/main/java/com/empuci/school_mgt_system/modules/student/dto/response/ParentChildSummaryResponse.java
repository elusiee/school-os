package com.empuci.school_mgt_system.modules.student.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A relationship-scoped dashboard snapshot for one child.
 *
 * <p>Every value is derived from the signed-in parent's own child link. Draft results are
 * deliberately excluded so guardians never see an unpublished position.</p>
 */
public record ParentChildSummaryResponse(
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        UUID branchId,
        String branchName,
        String classSectionName,
        String relationship,
        Boolean isPrimaryContact,
        String classTeacherName,
        String classTeacherPhone,
        String reportStatus,
        String reportTermName,
        String reportSessionName,
        Integer reportPosition,
        BigDecimal reportTotalScore,
        BigDecimal reportAverageScore,
        String reportGradeLabel,
        String reportTopSubjectName,
        BigDecimal reportTopSubjectScore,
        String reportTeacherRemark,
        Instant reportGeneratedAt,
        LocalDate attendanceFrom,
        LocalDate attendanceTo,
        long presentCount,
        long absentCount,
        long lateCount,
        long excusedCount,
        BigDecimal attendanceRatePercentage,
        String feeStatus,
        String feeTermName,
        long feeBillCount,
        BigDecimal feeTotalAmount,
        BigDecimal feeAmountPaid,
        BigDecimal feeBalanceDue,
        boolean reportAccessRestricted,
        String reportRestrictionReason
) {
    /** Keeps existing test and caller instantiations source-compatible. */
    public ParentChildSummaryResponse(
            UUID studentProfileId, String firstName, String lastName, String admissionNumber,
            UUID branchId, String branchName, String classSectionName, String relationship,
            Boolean isPrimaryContact, String classTeacherName, String classTeacherPhone,
            String reportStatus, String reportTermName, String reportSessionName,
            Integer reportPosition, BigDecimal reportTotalScore, BigDecimal reportAverageScore,
            String reportGradeLabel, String reportTopSubjectName, BigDecimal reportTopSubjectScore,
            String reportTeacherRemark, Instant reportGeneratedAt,
            LocalDate attendanceFrom, LocalDate attendanceTo,
            long presentCount, long absentCount, long lateCount, long excusedCount,
            BigDecimal attendanceRatePercentage, String feeStatus, String feeTermName,
            long feeBillCount, BigDecimal feeTotalAmount, BigDecimal feeAmountPaid,
            BigDecimal feeBalanceDue) {
        this(studentProfileId, firstName, lastName, admissionNumber, branchId, branchName,
                classSectionName, relationship, isPrimaryContact, classTeacherName, classTeacherPhone,
                reportStatus, reportTermName, reportSessionName, reportPosition, reportTotalScore,
                reportAverageScore, reportGradeLabel, reportTopSubjectName, reportTopSubjectScore,
                reportTeacherRemark, reportGeneratedAt, attendanceFrom, attendanceTo,
                presentCount, absentCount, lateCount, excusedCount, attendanceRatePercentage,
                feeStatus, feeTermName, feeBillCount, feeTotalAmount, feeAmountPaid, feeBalanceDue,
                false, null);
    }
}
