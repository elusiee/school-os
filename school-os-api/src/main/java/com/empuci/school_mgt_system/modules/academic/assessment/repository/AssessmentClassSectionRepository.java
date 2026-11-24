package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentClassSection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentClassSectionRepository extends JpaRepository<AssessmentClassSection, UUID> {
    List<AssessmentClassSection> findByAssessmentId(UUID assessmentId);
    void deleteByAssessmentId(UUID assessmentId);
}
