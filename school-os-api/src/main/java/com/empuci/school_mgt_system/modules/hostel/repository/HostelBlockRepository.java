package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelBlock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelBlockRepository extends JpaRepository<HostelBlock, UUID> {
    List<HostelBlock> findByOrganizationIdAndBranchIdAndBuildingIdOrderByNameAsc(
            UUID organizationId, UUID branchId, UUID buildingId);
    Optional<HostelBlock> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByOrganizationIdAndBranchIdAndBuildingIdAndCode(
            UUID organizationId, UUID branchId, UUID buildingId, String code);
}
