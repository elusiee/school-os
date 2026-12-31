package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelMaintenanceRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelMaintenanceRequestRepository extends JpaRepository<HostelMaintenanceRequest, UUID> {
    List<HostelMaintenanceRequest> findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(UUID organizationId, UUID branchId);
    Optional<HostelMaintenanceRequest> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
