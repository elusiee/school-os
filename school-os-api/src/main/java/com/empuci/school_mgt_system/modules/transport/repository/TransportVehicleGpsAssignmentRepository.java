package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportVehicleGpsAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportVehicleGpsAssignmentRepository extends JpaRepository<TransportVehicleGpsAssignment, UUID> {
    List<TransportVehicleGpsAssignment> findByOrganizationIdAndVehicleIdOrderByEffectiveFromDesc(UUID organizationId, UUID vehicleId);
    List<TransportVehicleGpsAssignment> findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(UUID organizationId, UUID branchId);
    Optional<TransportVehicleGpsAssignment> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
