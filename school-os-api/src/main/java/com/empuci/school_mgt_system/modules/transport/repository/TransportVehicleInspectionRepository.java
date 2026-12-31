package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportVehicleInspection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransportVehicleInspectionRepository extends JpaRepository<TransportVehicleInspection, UUID> {
    List<TransportVehicleInspection> findByOrganizationIdAndVehicleIdOrderByInspectedAtDesc(UUID organizationId, UUID vehicleId);
    List<TransportVehicleInspection> findByOrganizationIdAndBranchIdOrderByInspectedAtDesc(UUID organizationId, UUID branchId);
}
