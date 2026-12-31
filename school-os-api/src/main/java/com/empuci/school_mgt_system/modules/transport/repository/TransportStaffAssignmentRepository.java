package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportStaffAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportStaffAssignmentRepository extends JpaRepository<TransportStaffAssignment, UUID> {
    List<TransportStaffAssignment> findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(UUID organizationId, UUID branchId);
    List<TransportStaffAssignment> findByOrganizationIdAndStaffProfileIdOrderByEffectiveFromDesc(UUID organizationId, UUID staffProfileId);
    Optional<TransportStaffAssignment> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Query("""
        SELECT COUNT(a) FROM TransportStaffAssignment a
        WHERE a.organizationId = :orgId
          AND (:branchId IS NULL OR a.branchId = :branchId)
          AND a.status = com.empuci.school_mgt_system.modules.transport.entity.TransportStaffAssignment$Status.ACTIVE
          AND (a.effectiveTo IS NULL OR a.effectiveTo >= :today)
        """)
    long countActiveOrFutureForWindDown(
            @Param("orgId") UUID orgId,
            @Param("branchId") UUID branchId,
            @Param("today") LocalDate today);
}
