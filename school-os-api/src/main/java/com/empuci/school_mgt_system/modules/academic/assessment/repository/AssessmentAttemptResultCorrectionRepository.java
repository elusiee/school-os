package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptResultCorrection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentAttemptResultCorrectionRepository
        extends JpaRepository<AssessmentAttemptResultCorrection, UUID> {
    List<AssessmentAttemptResultCorrection> findByResultIdOrderByCorrectedAtDesc(UUID resultId);
}
