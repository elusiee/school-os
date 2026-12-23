package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCbtScoreReconciliation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentCbtScoreReconciliationRepository
        extends JpaRepository<AssessmentCbtScoreReconciliation, UUID> {
    List<AssessmentCbtScoreReconciliation> findByResultIdOrderByReconciledAtDesc(UUID resultId);
}
