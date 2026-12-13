package com.empuci.school_mgt_system.modules.careers.onboarding.repository;

import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerOnboardingTemplateRepository extends JpaRepository<CareerOnboardingTemplate, UUID> {
    List<CareerOnboardingTemplate> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    Optional<CareerOnboardingTemplate> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
