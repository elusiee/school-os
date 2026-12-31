package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportVehicleHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransportVehicleHistoryRepository extends JpaRepository<TransportVehicleHistory, UUID> {
    List<TransportVehicleHistory> findByOrganizationIdAndVehicleIdOrderByRecordedAtDesc(UUID organizationId, UUID vehicleId);
}
