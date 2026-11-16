package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentChangeRepository extends JpaRepository<AssessmentChange, UUID> {
    List<AssessmentChange> findByAssessmentIdOrderByCreatedAtDesc(UUID assessmentId);
}
