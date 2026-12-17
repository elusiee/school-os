package com.empuci.school_mgt_system.modules.student.repository;

import com.empuci.school_mgt_system.modules.student.dto.request.StudentSearchCriteria;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceRecord;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.finance.entity.StudentBill;
import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.time.LocalDate;
import java.util.UUID;

@Slf4j
public class StudentSpecification {

    public static Specification<StudentProfile> buildMissedAttendanceQuery(
            UUID branchId,
            UUID organizationId,
            LocalDate date,
            AttendanceStatus status,
            Set<UUID> allowedClassSections,
            Set<UUID> allowedStudents,
            boolean unrestricted
    ) {
        return (root, query, cb) -> {
            if (branchId == null || organizationId == null) return cb.disjunction();

            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("branch").get("id"), branchId));
            predicates.add(cb.equal(root.get("organization").get("id"), organizationId));

            if (!unrestricted) {
                List<Predicate> resourcePredicates = new ArrayList<>();
                if (allowedClassSections != null && !allowedClassSections.isEmpty()) {
                    resourcePredicates.add(root.get("currentClassSection").get("id").in(allowedClassSections));
                }
                if (allowedStudents != null && !allowedStudents.isEmpty()) {
                    resourcePredicates.add(root.get("id").in(allowedStudents));
                }
                if (resourcePredicates.isEmpty()) return cb.disjunction();
                predicates.add(cb.or(resourcePredicates.toArray(new Predicate[0])));
            }

            Subquery<UUID> attendanceSubquery = query.subquery(UUID.class);
            Root<AttendanceRecord> attendanceRoot = attendanceSubquery.from(AttendanceRecord.class);
            attendanceSubquery.select(attendanceRoot.get("studentProfile").get("id"))
                    .where(
                            cb.equal(attendanceRoot.get("status"), status),
                            cb.equal(attendanceRoot.get("date"), date)
                    );
            predicates.add(cb.not(root.get("id").in(attendanceSubquery)));

            query.distinct(true);
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<StudentProfile> buildDynamicQuery(StudentSearchCriteria criteria, Set<UUID> allowedClassSections) {
        return buildDynamicQuery(criteria, allowedClassSections, null, null);
    }

    public static Specification<StudentProfile> buildDynamicQuery(
            StudentSearchCriteria criteria,
            Set<UUID> allowedClassSections,
            UUID forcedBranchId,
            UUID forcedOrganizationId
    ) {
        return buildDynamicQuery(criteria, allowedClassSections, null, forcedBranchId, forcedOrganizationId);
    }

    public static Specification<StudentProfile> buildDynamicQuery(
            StudentSearchCriteria criteria,
            Set<UUID> allowedClassSections,
            Set<UUID> allowedStudents,
            UUID forcedBranchId,
            UUID forcedOrganizationId
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (forcedBranchId != null) {
                predicates.add(cb.equal(root.get("branch").get("id"), forcedBranchId));
            }
            if (forcedOrganizationId != null) {
                predicates.add(cb.equal(root.get("organization").get("id"), forcedOrganizationId));
            }

            // 1. Role-Based Security Isolation (Enforced for Teachers)
            if (allowedClassSections != null || allowedStudents != null) {
                List<Predicate> resourcePredicates = new ArrayList<>();
                if (allowedClassSections != null && !allowedClassSections.isEmpty())
                    resourcePredicates.add(root.get("currentClassSection").get("id").in(allowedClassSections));
                if (allowedStudents != null && !allowedStudents.isEmpty())
                    resourcePredicates.add(root.get("id").in(allowedStudents));
                if (resourcePredicates.isEmpty()) predicates.add(cb.disjunction());
                else predicates.add(cb.or(resourcePredicates.toArray(new Predicate[0])));
            }
            if (criteria.classSectionId() != null) {
                predicates.add(cb.equal(
                        root.get("currentClassSection").get("id"),
                        criteria.classSectionId()
                ));
            }

            // 2. Core Text Search (First Name, Last Name, Admission Number)
            if (criteria.nameOrId() != null && !criteria.nameOrId().isBlank()) {
                String searchPattern = "%" + criteria.nameOrId().trim().toLowerCase() + "%";
                Predicate firstNameMatch = cb.like(cb.lower(root.get("firstName")), searchPattern);
                Predicate lastNameMatch = cb.like(cb.lower(root.get("lastName")), searchPattern);
                Predicate otherNamesMatch = cb.like(cb.lower(root.get("otherNames")), searchPattern);
                Predicate admissionNoMatch = cb.like(cb.lower(root.get("admissionNumber")), searchPattern);
                predicates.add(cb.or(firstNameMatch, lastNameMatch, otherNamesMatch, admissionNoMatch));
            }

            // 3. Branch Isolation Guard
            if (criteria.branchId() != null && forcedBranchId == null) {
                predicates.add(cb.equal(root.get("branch").get("id"), criteria.branchId()));
            }

            // 4. Enrollment Status Check (Type-Safe Enum Mapping)
            if (criteria.enrollmentStatus() != null && !criteria.enrollmentStatus().isBlank()) {
                try {
                    EnrollmentStatus statusEnum = EnrollmentStatus.valueOf(criteria.enrollmentStatus().trim().toUpperCase());
                    predicates.add(cb.equal(root.get("enrollmentStatus"), statusEnum));
                } catch (IllegalArgumentException e) {
                    // Skip invalid enum arguments gracefully
                }
            }

            // 5. Registration Date Range Filters
            if (criteria.admissionDateFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("admissionDate"), criteria.admissionDateFrom()));
            }
            if (criteria.admissionDateTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("admissionDate"), criteria.admissionDateTo()));
            }

            // 6. 📚 MACRO CLASS LEVEL FILTER (Requires Join to ClassSection -> Classes)
            if (criteria.classId() != null && allowedClassSections == null && criteria.classSectionId() == null) {
                // Join from student_profiles to class_sections table dynamically
                Join<StudentProfile, ClassSection> sectionJoin =
                        root.join("currentClassSection", JoinType.INNER);
                predicates.add(cb.equal(sectionJoin.get("classes").get("id"), criteria.classId()));
            }

            // 7. 📅 ATTENDANCE STATUS FILTER (Requires Subquery to AttendanceRecord)
            // =====================================================================
            // 📅 7. UPGRADED DATE-AWARE ATTENDANCE STATUS FILTER
            // =====================================================================
            if (criteria.attendanceStatus() != null && !criteria.attendanceStatus().isBlank()) {
                try {
                    com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus targetAttendanceEnum =
                            com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus.valueOf(criteria.attendanceStatus().trim().toUpperCase());

                    Subquery<UUID> attendanceSubquery = query.subquery(UUID.class);
                    Root<AttendanceRecord> attendanceRoot = attendanceSubquery.from(AttendanceRecord.class);

                    // Build dynamic predicates list for the internal attendance subquery
                    List<Predicate> attendancePredicates = new ArrayList<>();
                    attendancePredicates.add(cb.equal(attendanceRoot.get("status"), targetAttendanceEnum));

                    // 🎯 THE FIX: If the user provides a specific registration start date, pin the attendance search to that day!
                    if (criteria.admissionDateFrom() != null) {
                        attendancePredicates.add(cb.equal(attendanceRoot.get("date"), criteria.admissionDateFrom()));
                    }

                    attendanceSubquery.select(attendanceRoot.get("studentProfile").get("id"))
                            .where(cb.and(attendancePredicates.toArray(new Predicate[0])));

                    predicates.add(root.get("id").in(attendanceSubquery));
                } catch (IllegalArgumentException e) {
                    log.error("Criteria Query Warning: Bypassed invalid attendanceStatus argument token: [{}]", criteria.attendanceStatus());
                }
            }


            // 8. 💰 FINANCIAL/FEES STATUS FILTER (Requires Subquery to StudentBill)
            // =====================================================================
            // 💰 8. AGGREGATED FINANCIAL/FEES STATUS FILTER (PAID, UNPAID, PARTIALLY_PAID)
            // =====================================================================
            if (criteria.financialStatus() != null && !criteria.financialStatus().isBlank()) {
                Subquery<UUID> billSubquery = query.subquery(UUID.class);
                Root<StudentBill> billRoot = billSubquery.from(StudentBill.class);

                // Group the subquery criteria by student profile partition
                billSubquery.select(billRoot.get("studentProfile").get("id"));

                String requestedFinancialStatus = criteria.financialStatus().trim().toUpperCase();

                // Build dynamic status evaluation checks matching the summed totals across columns
                switch (requestedFinancialStatus) {
                    case "PAID" -> {
                        // PAID: The sum of all outstanding balances due is completely cleared down to 0
                        billSubquery.groupBy(billRoot.get("studentProfile").get("id"))
                                .having(cb.le(cb.sum(billRoot.get("balanceDue")), java.math.BigDecimal.ZERO));
                        predicates.add(root.get("id").in(billSubquery));
                    }
                    case "PARTIALLY_PAID" -> {
                        // PARTIALLY_PAID: They have deposited some money (sum(amountPaid) > 0) but still owe money (sum(balanceDue) > 0)
                        billSubquery.groupBy(billRoot.get("studentProfile").get("id"))
                                .having(cb.and(
                                        cb.gt(cb.sum(billRoot.get("amountPaid")), java.math.BigDecimal.ZERO),
                                        cb.gt(cb.sum(billRoot.get("balanceDue")), java.math.BigDecimal.ZERO)
                                ));
                        predicates.add(root.get("id").in(billSubquery));
                    }
                    case "UNPAID" -> {
                        // UNPAID: They have paid absolutely nothing yet (sum(amountPaid) <= 0) and have an outstanding balance due
                        billSubquery.groupBy(billRoot.get("studentProfile").get("id"))
                                .having(cb.and(
                                        cb.le(cb.sum(billRoot.get("amountPaid")), java.math.BigDecimal.ZERO),
                                        cb.gt(cb.sum(billRoot.get("balanceDue")), java.math.BigDecimal.ZERO)
                                ));
                        predicates.add(root.get("id").in(billSubquery));
                    }
                }
            }



            // 9. 👨‍👩‍👦 LINKED PARENT PRESENCE CHECK (Correlates with ParentStudentMapping)
            if (criteria.hasLinkedParent() != null) {
                Subquery<UUID> parentSubquery = query.subquery(UUID.class);
                Root<ParentStudentMapping> parentRoot = parentSubquery.from(ParentStudentMapping.class);
                parentSubquery.select(parentRoot.get("studentProfile").get("id"));

                if (criteria.hasLinkedParent()) {
                    predicates.add(root.get("id").in(parentSubquery));
                } else {
                    predicates.add(cb.not(root.get("id").in(parentSubquery)));
                }
            }

            // Deduplicate return records when handling collection subqueries
            query.distinct(true);

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
