package com.empuci.school_mgt_system.modules.academic.timetable.repository;

import com.empuci.school_mgt_system.modules.academic.timetable.entity.Timetable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TimetableRepository extends JpaRepository<Timetable, UUID> {

    List<Timetable> findByBranchIdOrderByCreatedAtDesc(UUID branchId);

    @Query("""
        select t from Timetable t
        where t.branch.id = :branchId
          and (:academicSessionId is null or t.academicSession.id = :academicSessionId)
          and (:termId is null or t.term.id = :termId)
        order by t.createdAt desc
        """)
    List<Timetable> searchByBranch(
            @Param("branchId") UUID branchId,
            @Param("academicSessionId") UUID academicSessionId,
            @Param("termId") UUID termId);

    Optional<Timetable> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Timetable> findByIdAndBranchId(UUID id, UUID branchId);

    Optional<Timetable> findByBranchIdAndAcademicSessionIdAndTermId(
            UUID branchId, UUID academicSessionId, UUID termId);

    boolean existsByBranchIdAndAcademicSessionIdAndTermId(
            UUID branchId, UUID academicSessionId, UUID termId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Timetable t where t.id = :id")
    Optional<Timetable> findForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"versions"})
    @Query("select t from Timetable t where t.id = :id and t.organization.id = :organizationId")
    Optional<Timetable> findWithVersionsByIdAndOrganizationId(
            @Param("id") UUID id, @Param("organizationId") UUID organizationId);
}
