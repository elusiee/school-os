package com.empuci.school_mgt_system.modules.careers.onboarding.repository;

import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingHandoffCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CareerOnboardingHandoffCategoryRepository extends JpaRepository<CareerOnboardingHandoffCategory, UUID> {
    List<CareerOnboardingHandoffCategory> findByHandoffIdOrderBySortOrderAsc(UUID handoffId);
}
