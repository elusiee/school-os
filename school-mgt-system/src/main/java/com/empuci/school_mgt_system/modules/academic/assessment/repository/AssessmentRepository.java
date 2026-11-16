package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentRepository extends JpaRepository<Assessment, UUID> {

    List<Assessment> findByBranchIdOrderByStartDateDesc(UUID branchId);

    @Query("""
        select a from Assessment a
        where a.branch.id = :branchId
          and (:academicSessionId is null or a.academicSession.id = :academicSessionId)
          and (:termId is null or a.term.id = :termId)
          and (:activeOnly = false or a.isActive = true)
        order by a.startDate desc, a.name asc
        """)
    List<Assessment> searchByBranch(
            @Param("branchId") UUID branchId,
            @Param("academicSessionId") UUID academicSessionId,
            @Param("termId") UUID termId,
            @Param("activeOnly") boolean activeOnly);

    Optional<Assessment> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Assessment> findByIdAndBranchId(UUID id, UUID branchId);

    boolean existsByBranchIdAndTermIdAndName(UUID branchId, UUID termId, String name);

    boolean existsByBranchIdAndTermIdAndNameAndIdNot(UUID branchId, UUID termId, String name, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Assessment a where a.id = :id")
    Optional<Assessment> findForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"versions", "classSections", "classSections.classSection"})
    @Query("select a from Assessment a where a.id = :id and a.organization.id = :organizationId")
    Optional<Assessment> findWithVersionsByIdAndOrganizationId(
            @Param("id") UUID id, @Param("organizationId") UUID organizationId);
}
