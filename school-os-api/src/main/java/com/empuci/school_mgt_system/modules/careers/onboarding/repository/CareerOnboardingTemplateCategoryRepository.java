package com.empuci.school_mgt_system.modules.careers.onboarding.repository;

import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingTemplateCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CareerOnboardingTemplateCategoryRepository extends JpaRepository<CareerOnboardingTemplateCategory, UUID> {
    List<CareerOnboardingTemplateCategory> findByTemplateVersionIdOrderBySortOrderAsc(UUID templateVersionId);
}
