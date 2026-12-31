package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportVehicleAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportVehicleAssignmentRepository extends JpaRepository<TransportVehicleAssignment, UUID> {
    List<TransportVehicleAssignment> findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(UUID organizationId, UUID branchId);
    List<TransportVehicleAssignment> findByOrganizationIdAndVehicleIdOrderByEffectiveFromDesc(UUID organizationId, UUID vehicleId);
    Optional<TransportVehicleAssignment> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Query("""
        SELECT COUNT(a) FROM TransportVehicleAssignment a
        WHERE a.organizationId = :orgId
          AND (:branchId IS NULL OR a.branchId = :branchId)
          AND a.status = com.empuci.school_mgt_system.modules.transport.entity.TransportVehicleAssignment$Status.ACTIVE
          AND (a.effectiveTo IS NULL OR a.effectiveTo >= :today)
        """)
    long countActiveOrFutureForWindDown(
            @Param("orgId") UUID orgId,
            @Param("branchId") UUID branchId,
            @Param("today") LocalDate today);
}
