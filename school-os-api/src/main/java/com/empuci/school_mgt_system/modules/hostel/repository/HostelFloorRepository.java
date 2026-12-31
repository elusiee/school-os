package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelFloor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelFloorRepository extends JpaRepository<HostelFloor, UUID> {
    List<HostelFloor> findByOrganizationIdAndBranchIdAndBlockIdOrderByFloorNumberAsc(
            UUID organizationId, UUID branchId, UUID blockId);
    Optional<HostelFloor> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByOrganizationIdAndBranchIdAndBlockIdAndFloorNumber(
            UUID organizationId, UUID branchId, UUID blockId, Integer floorNumber);
}
