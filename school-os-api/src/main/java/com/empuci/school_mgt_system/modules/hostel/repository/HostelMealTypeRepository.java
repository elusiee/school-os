package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelMealType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelMealTypeRepository extends JpaRepository<HostelMealType, UUID> {
    List<HostelMealType> findByOrganizationIdAndBranchIdOrderBySortOrderAscNameAsc(UUID organizationId, UUID branchId);
    Optional<HostelMealType> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByOrganizationIdAndBranchIdAndCode(UUID organizationId, UUID branchId, String code);
}
