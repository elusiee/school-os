package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentPaperTemplateRepository extends JpaRepository<AssessmentPaperTemplate, UUID> {
    List<AssessmentPaperTemplate> findByOrganizationIdAndArchivedAtIsNullOrderByName(UUID organizationId);
    Optional<AssessmentPaperTemplate> findByIdAndOrganizationIdAndArchivedAtIsNull(UUID id, UUID organizationId);
    Optional<AssessmentPaperTemplate> findFirstByOrganizationIdAndDefaultTemplateTrueAndArchivedAtIsNull(
            UUID organizationId);
    boolean existsByOrganizationIdAndNameIgnoreCaseAndArchivedAtIsNullAndIdNot(
            UUID organizationId, String name, UUID id);
    boolean existsByOrganizationIdAndNameIgnoreCaseAndArchivedAtIsNull(UUID organizationId, String name);
}
