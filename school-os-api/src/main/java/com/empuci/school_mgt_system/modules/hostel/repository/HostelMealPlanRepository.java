package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelMealPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelMealPlanRepository extends JpaRepository<HostelMealPlan, UUID> {
    List<HostelMealPlan> findByOrganizationIdAndBranchIdOrderByNameAsc(UUID organizationId, UUID branchId);
    Optional<HostelMealPlan> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByOrganizationIdAndBranchIdAndCode(UUID organizationId, UUID branchId, String code);
}
