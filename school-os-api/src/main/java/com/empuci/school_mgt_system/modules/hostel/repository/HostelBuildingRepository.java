package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelBuilding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelBuildingRepository extends JpaRepository<HostelBuilding, UUID> {
    List<HostelBuilding> findByOrganizationIdAndBranchIdOrderByNameAsc(UUID organizationId, UUID branchId);
    Optional<HostelBuilding> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByOrganizationIdAndBranchIdAndCode(UUID organizationId, UUID branchId, String code);
}
