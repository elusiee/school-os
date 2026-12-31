package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportStudentAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportStudentAllocationRepository extends JpaRepository<TransportStudentAllocation, UUID> {
    List<TransportStudentAllocation> findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(UUID organizationId, UUID branchId);
    List<TransportStudentAllocation> findByOrganizationIdAndBranchIdAndStatusOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, TransportStudentAllocation.Status status);
    List<TransportStudentAllocation> findByOrganizationIdAndStudentProfileIdOrderByEffectiveFromDesc(
            UUID organizationId, UUID studentProfileId);
    Optional<TransportStudentAllocation> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);

    @Query("""
        SELECT COUNT(a) FROM TransportStudentAllocation a
        WHERE a.organizationId = :orgId
          AND (:branchId IS NULL OR a.branchId = :branchId)
          AND a.status IN ('PENDING_APPROVAL', 'APPROVED', 'ACTIVE')
          AND (a.effectiveTo IS NULL OR a.effectiveTo >= :today)
        """)
    long countActiveOrFutureForWindDown(
            @Param("orgId") UUID orgId,
            @Param("branchId") UUID branchId,
            @Param("today") LocalDate today);

    /** Fetches occupying allocations overlapping the requested date window for exact day-level capacity checks. */
    @Query("""
        SELECT a FROM TransportStudentAllocation a
        WHERE a.organizationId = :orgId
          AND a.branchId = :branchId
          AND a.routeId = :routeId
          AND a.direction = :direction
          AND a.status IN ('APPROVED', 'ACTIVE')
          AND a.effectiveFrom <= :endBound
          AND (a.effectiveTo IS NULL OR a.effectiveTo >= :startBound)
        """)
    List<TransportStudentAllocation> findOverlappingOccupying(
            @Param("orgId") UUID orgId,
            @Param("branchId") UUID branchId,
            @Param("routeId") UUID routeId,
            @Param("direction") TransportStudentAllocation.Direction direction,
            @Param("startBound") LocalDate startBound,
            @Param("endBound") LocalDate endBound);
}
