package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportGpsAssignmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransportGpsAssignmentHistoryRepository extends JpaRepository<TransportGpsAssignmentHistory, UUID> {
    List<TransportGpsAssignmentHistory> findByOrganizationIdAndVehicleIdOrderByRecordedAtDesc(UUID organizationId, UUID vehicleId);
}
