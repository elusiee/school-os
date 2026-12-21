package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentPaperSectionRepository extends JpaRepository<AssessmentPaperSection, UUID> {
    List<AssessmentPaperSection> findByVersionIdOrderBySectionOrder(UUID versionId);
    void deleteByVersionId(UUID versionId);
}
