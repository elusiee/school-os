package com.empuci.school_mgt_system.modules.grading.dto.response;

import com.empuci.school_mgt_system.modules.grading.dto.SubjectResult;
import com.empuci.school_mgt_system.modules.grading.entity.TermResultStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ReportCardResponse(
        UUID id,

        TermSummary term,
        ClassSectionSummary classSection,
        AcademicSessionSummary academicSession,
        StudentSummary studentProfile,
        OrganizationSummary organization,

        String studentName,
        String admissionNumber,

        BigDecimal totalScore,
        BigDecimal averageScore,
        BigDecimal gpa,
        UUID gradeScaleId,
        Integer position,
        TermResultStatus status,

        List<SubjectResult> subjects,

        Map<String, String> coscholasticSkills,
        Map<String, Object> performanceMetrics,

        String classTeacherName,
        String teacherRemark,
        String principalRemark,

        long totalPresent,
        long totalAbsent,
        long totalLate,
        long totalExcused,
        BigDecimal attendanceRatePercentage,

        Instant generatedAt,
        Map<String, Object> signatorySnapshot
) {

    public ReportCardResponse(
            UUID id, TermSummary term, ClassSectionSummary classSection, AcademicSessionSummary academicSession,
            StudentSummary studentProfile, OrganizationSummary organization, String studentName, String admissionNumber,
            BigDecimal totalScore, BigDecimal averageScore, BigDecimal gpa, UUID gradeScaleId, Integer position,
            TermResultStatus status, List<SubjectResult> subjects, Map<String, String> coscholasticSkills,
            Map<String, Object> performanceMetrics, String classTeacherName, String teacherRemark, String principalRemark,
            long totalPresent, long totalAbsent, long totalLate, long totalExcused, BigDecimal attendanceRatePercentage,
            Instant generatedAt) {
        this(id, term, classSection, academicSession, studentProfile, organization, studentName, admissionNumber,
                totalScore, averageScore, gpa, gradeScaleId, position, status, subjects, coscholasticSkills,
                performanceMetrics, classTeacherName, teacherRemark, principalRemark, totalPresent, totalAbsent,
                totalLate, totalExcused, attendanceRatePercentage, generatedAt, null);
    }

    public record TermSummary(
            UUID id,
            String name
    ) {}

    public record ClassSectionSummary(
            UUID id,
            String className,
            String sectionName
    ) {
        /** Keeps existing Java call sites source-compatible. */
        public ClassSectionSummary(UUID id) {
            this(id, null, null);
        }
    }

    public record AcademicSessionSummary(
            UUID id,
            String name
    ) {}

    public record StudentSummary(
            UUID id,
            String firstName,
            String lastName,
            String admissionNumber,
            String gender,
            String dateOfBirth
    ) {
        // Keep existing call sites source-compatible while adding response fields.
        public StudentSummary(UUID id, String firstName, String lastName, String admissionNumber) {
            this(id, firstName, lastName, admissionNumber, null, null);
        }
    }

    public record OrganizationSummary(
            UUID id,
            String name,
            String address,
            String phone,
            String email,
            Object brandingConfig
    ) {
        public OrganizationSummary(UUID id, String name) {
            this(id, name, null, null, null, null);
        }
    }
}