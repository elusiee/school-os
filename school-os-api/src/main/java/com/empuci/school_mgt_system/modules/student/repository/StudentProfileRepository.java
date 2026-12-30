package com.empuci.school_mgt_system.modules.student.repository;


import com.empuci.school_mgt_system.common.repository.BranchScopedRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentProfileRepository extends BranchScopedRepository<StudentProfile, UUID>, JpaSpecificationExecutor<StudentProfile> {
    long countByOrganizationId(UUID organizationId);
    long countByOrganizationIdAndBranchId(UUID organizationId, UUID branchId);
    long countByOrganizationIdAndBranchIdAndIsArchivedFalse(UUID organizationId, UUID branchId);
    long countByOrganizationIdAndEnrollmentStatus(UUID organizationId, EnrollmentStatus enrollmentStatus);

    long countByOrganizationIdAndIsArchivedTrue(UUID organizationId);
    long countByCurrentClassSectionIdIn(Collection<UUID> sectionIds);
    org.springframework.data.domain.Page<StudentProfile> findByBranchId(UUID branchId, org.springframework.data.domain.Pageable pageable);
    org.springframework.data.domain.Page<StudentProfile> findByBranchIdAndCurrentClassSectionId(UUID branchId, UUID sectionId, org.springframework.data.domain.Pageable pageable);
    java.util.Optional<StudentProfile> findByIdAndBranchId(UUID id, UUID branchId);
    java.util.Optional<StudentProfile> findByIdAndOrganizationId(UUID id, UUID organizationId);
    java.util.Optional<StudentProfile> findByIdAndBranchIdAndOrganizationId(
            UUID id, UUID branchId, UUID organizationId);

    @Query("""
        SELECT s
        FROM StudentProfile s
        WHERE s.organization.id = :organizationId
          AND s.branch.id = :branchId
          AND s.isArchived = false
          AND (
              (SELECT COUNT(m)
               FROM ParentStudentMapping m
               WHERE m.studentProfile.id = s.id
                 AND m.organizationId = :organizationId
                 AND m.parent.isActive = true
                 AND m.parent.isArchived = false) <> 1
              OR EXISTS (
                  SELECT r
                  FROM GateParentRelationshipReconciliation r
                  WHERE r.organization.id = :organizationId
                    AND r.studentProfile.id = s.id
                    AND r.status IN :unresolvedStatuses
              )
          )
        ORDER BY s.lastName, s.firstName
        """)
    Page<StudentProfile> findParentRelationshipIssues(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("unresolvedStatuses") Collection<com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipStatus> unresolvedStatuses,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s
            FROM StudentProfile s
            WHERE s.id = :studentId
              AND s.branch.id = :branchId
              AND s.organization.id = :organizationId
            """)
    Optional<StudentProfile> findForGateMovement(
            @Param("studentId") UUID studentId,
            @Param("branchId") UUID branchId,
            @Param("organizationId") UUID organizationId);
    java.util.List<StudentProfile> findByBranchId(UUID branchId);
    boolean existsByBranchIdAndAdmissionNumber(UUID branchId, String admissionNumber);


    // 2. Global Branch Search (When no specific classroom section filter is checked)
    @Query("""
        SELECT s FROM StudentProfile s
        WHERE s.branch.id = :branchId
        AND (LOWER(s.firstName) LIKE LOWER(CONCAT('%', :search, '%'))
             OR LOWER(s.lastName) LIKE LOWER(CONCAT('%', :search, '%'))
             OR LOWER(s.admissionNumber) LIKE LOWER(CONCAT('%', :search, '%')))
    """)
    Page<StudentProfile> searchGlobalBranch(
            @Param("branchId") UUID branchId,
            @Param("search") String search,
            Pageable pageable
    );

    // 3. Isolated Class Section Search (Filters strictly within a specific classroom arm)
    @Query("""
        SELECT s FROM StudentProfile s
        WHERE s.branch.id = :branchId
        AND s.currentClassSection.id = :sectionId
        AND (LOWER(s.firstName) LIKE LOWER(CONCAT('%', :search, '%'))
             OR LOWER(s.lastName) LIKE LOWER(CONCAT('%', :search, '%'))
             OR LOWER(s.admissionNumber) LIKE LOWER(CONCAT('%', :search, '%')))
    """)
    Page<StudentProfile> searchWithinSection(
            @Param("branchId") UUID branchId,
            @Param("sectionId") UUID sectionId,
            @Param("search") String search,
            Pageable pageable
    );

    // Spring Data JPA automatically maps this to search just by section ID
    Page<StudentProfile> findByCurrentClassSectionId(UUID sectionId, Pageable pageable);

    List<StudentProfile> findByCurrentClassSectionId(UUID sectionId);

    List<StudentProfile> findByCurrentClassSectionIdAndEnrollmentStatus(
            UUID sectionId, EnrollmentStatus enrollmentStatus);

    List<StudentProfile> findByOrganizationIdAndEnrollmentStatus(
            UUID organizationId, EnrollmentStatus enrollmentStatus);

    List<StudentProfile> findByBranchIdAndEnrollmentStatus(
            UUID branchId, EnrollmentStatus enrollmentStatus);

    List<StudentProfile> findByCurrentClassSectionIdInAndEnrollmentStatus(
            Collection<UUID> sectionIds, EnrollmentStatus enrollmentStatus);

    long countByCurrentClassSectionIdInAndEnrollmentStatus(
            Collection<UUID> sectionIds, EnrollmentStatus enrollmentStatus);

    // Custom global search within a section (Remove branch fields from the query)
    @Query("SELECT s FROM StudentProfile s WHERE s.currentClassSection.id = :sectionId AND " +
            "(LOWER(s.firstName) LIKE LOWER(CONCAT('%', :search, '%')) OR LOWER(s.lastName) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<StudentProfile> searchWithinSectionGlobal(UUID sectionId, String search, Pageable pageable);

    // Custom global search across all branches
    @Query("SELECT s FROM StudentProfile s WHERE LOWER(s.firstName) LIKE LOWER(CONCAT('%', :search, '%')) OR LOWER(s.lastName) LIKE LOWER(CONCAT('%', :search, '%'))")
    Page<StudentProfile> searchGlobalAllBranches(String search, Pageable pageable);

    // 1. Used to locate duplicates when an admission number is supplied explicitly
    Optional<StudentProfile> findByBranchIdAndAdmissionNumber(UUID branchId, String admissionNumber);

    // 2. Used to locate duplicates when the admission number cell is blank (Implicit structural comparison)
    Optional<StudentProfile> findFirstByBranchIdAndFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirth(
            UUID branchId, String firstName, String lastName, LocalDate dateOfBirth
    );

    // Allows Admin to look up profiles by explicit Branch ID, while keeping Tenant isolation locked down
    @Query("SELECT s FROM StudentProfile s WHERE s.organization.id = ?#{T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()} " +
            "AND s.branch.id = :targetBranchId " +
            "AND (?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()} IS NULL " +
            "OR s.branch.id = ?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()})")
    List<StudentProfile> findByExplicitBranchSecurely(@Param("targetBranchId") UUID targetBranchId);

    @Query("""
    SELECT s
    FROM StudentProfile s
    WHERE s.currentClassSection.id = :sectionId
      AND s.branch.id = :branchId
      AND s.organization.id = :organizationId
""")
    List<StudentProfile> findBySectionBranchAndOrganization(
            @Param("sectionId") UUID sectionId,
            @Param("branchId") UUID branchId,
            @Param("organizationId") UUID organizationId
    );

    @Query("""
    SELECT s
    FROM StudentProfile s
    WHERE s.id IN :studentIds
      AND s.branch.id = :branchId
      AND s.currentClassSection.id = :classSectionId
""")
    List<StudentProfile> findAllByIdInAndBranchIdAndCurrentClassSectionId(
            @Param("studentIds") Collection<UUID> studentIds,
            @Param("branchId") UUID branchId,
            @Param("classSectionId") UUID classSectionId
    );
}
