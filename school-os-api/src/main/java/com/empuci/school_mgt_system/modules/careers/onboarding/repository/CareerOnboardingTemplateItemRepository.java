package com.empuci.school_mgt_system.modules.careers.onboarding.repository;

import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingTemplateItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CareerOnboardingTemplateItemRepository extends JpaRepository<CareerOnboardingTemplateItem, UUID> {
    List<CareerOnboardingTemplateItem> findByCategoryIdOrderBySortOrderAsc(UUID categoryId);
}
