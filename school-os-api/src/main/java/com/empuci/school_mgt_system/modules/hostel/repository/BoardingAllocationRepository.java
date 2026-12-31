package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.BoardingAllocation;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BoardingAllocationRepository extends JpaRepository<BoardingAllocation, UUID> {

    List<BoardingAllocation> findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(UUID organizationId, UUID branchId);

    List<BoardingAllocation> findByOrganizationIdAndBranchIdAndStatusOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, BoardingAllocationStatus status);

    List<BoardingAllocation> findByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEffectiveStartDateDesc(
            UUID organizationId, UUID branchId, UUID studentProfileId);

    List<BoardingAllocation> findByOrganizationIdAndStudentProfileIdOrderByEffectiveStartDateDesc(
            UUID organizationId, UUID studentProfileId);

    Optional<BoardingAllocation> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT a FROM BoardingAllocation a
        WHERE a.id = :id
          AND a.organizationId = :organizationId
          AND a.branchId = :branchId
        """)
    Optional<BoardingAllocation> findByIdForUpdate(
            @Param("id") UUID id,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId
    );

    @Query("""
        SELECT COUNT(a) FROM BoardingAllocation a
        WHERE a.organizationId = :organizationId
          AND (:branchId IS NULL OR a.branchId = :branchId)
          AND a.status IN :statuses
        """)
    long countActiveByScope(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("statuses") Collection<BoardingAllocationStatus> statuses
    );

    @Query("""
        SELECT COUNT(a) > 0 FROM BoardingAllocation a
        WHERE a.organizationId = :organizationId
          AND a.bedId = :bedId
          AND a.status IN :statuses
          AND (:excludeId IS NULL OR a.id <> :excludeId)
          AND a.effectiveStartDate < :endDate
          AND COALESCE(a.actualEndDate, a.plannedEndDate, :openEnd) > :startDate
        """)
    boolean existsOverlappingBedAllocation(
            @Param("organizationId") UUID organizationId,
            @Param("bedId") UUID bedId,
            @Param("statuses") Collection<BoardingAllocationStatus> statuses,
            @Param("excludeId") UUID excludeId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("openEnd") LocalDate openEnd
    );

    @Query("""
        SELECT COUNT(a) > 0 FROM BoardingAllocation a
        WHERE a.organizationId = :organizationId
          AND a.studentProfileId = :studentProfileId
          AND a.status IN :statuses
          AND (:excludeId IS NULL OR a.id <> :excludeId)
          AND a.effectiveStartDate < :endDate
          AND COALESCE(a.actualEndDate, a.plannedEndDate, :openEnd) > :startDate
        """)
    boolean existsOverlappingStudentAllocation(
            @Param("organizationId") UUID organizationId,
            @Param("studentProfileId") UUID studentProfileId,
            @Param("statuses") Collection<BoardingAllocationStatus> statuses,
            @Param("excludeId") UUID excludeId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("openEnd") LocalDate openEnd
    );
}
