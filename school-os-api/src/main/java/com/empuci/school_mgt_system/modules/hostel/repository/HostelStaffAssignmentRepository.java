package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelStaffAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelStaffAssignmentRepository extends JpaRepository<HostelStaffAssignment, UUID> {
    List<HostelStaffAssignment> findByOrganizationIdAndBranchIdAndBuildingIdOrderByEffectiveFromDesc(
            UUID organizationId, UUID branchId, UUID buildingId);
    List<HostelStaffAssignment> findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(
            UUID organizationId, UUID branchId);
    Optional<HostelStaffAssignment> findByIdAndOrganizationIdAndBranchId(
            UUID id, UUID organizationId, UUID branchId);
}
