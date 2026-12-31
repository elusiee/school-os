package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelMealPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface HostelMealPlanItemRepository extends JpaRepository<HostelMealPlanItem, UUID> {
    List<HostelMealPlanItem> findByOrganizationIdAndBranchIdAndMealPlanId(
            UUID organizationId, UUID branchId, UUID mealPlanId);
    boolean existsByMealPlanIdAndMealTypeId(UUID mealPlanId, UUID mealTypeId);
}
