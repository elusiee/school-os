package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AssessmentPaperConfigRepository extends JpaRepository<AssessmentPaperConfig, UUID> {
    Optional<AssessmentPaperConfig> findByVersionId(UUID versionId);
}
