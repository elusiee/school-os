package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportVehicleMaintenanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportVehicleMaintenanceRecordRepository extends JpaRepository<TransportVehicleMaintenanceRecord, UUID> {
    List<TransportVehicleMaintenanceRecord> findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(UUID organizationId, UUID branchId);
    List<TransportVehicleMaintenanceRecord> findByOrganizationIdAndVehicleIdOrderByCreatedAtDesc(UUID organizationId, UUID vehicleId);
    Optional<TransportVehicleMaintenanceRecord> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    long countByOrganizationIdAndVehicleIdAndBlocksOperationTrueAndClearedForUseFalseAndStatusNotIn(
            UUID organizationId, UUID vehicleId, List<TransportVehicleMaintenanceRecord.Status> statuses);
}
