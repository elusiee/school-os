package com.empuci.school_mgt_system.modules.careers.onboarding.repository;

import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingTemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerOnboardingTemplateVersionRepository extends JpaRepository<CareerOnboardingTemplateVersion, UUID> {
    List<CareerOnboardingTemplateVersion> findByTemplateIdOrderByVersionNumberDesc(UUID templateId);
    Optional<CareerOnboardingTemplateVersion> findTopByTemplateIdOrderByVersionNumberDesc(UUID templateId);
    Optional<CareerOnboardingTemplateVersion> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
