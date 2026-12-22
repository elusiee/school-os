package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCbtScoreTransfer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AssessmentCbtScoreTransferRepository
        extends JpaRepository<AssessmentCbtScoreTransfer, UUID> {
    Optional<AssessmentCbtScoreTransfer> findByAttemptId(UUID attemptId);
    Optional<AssessmentCbtScoreTransfer> findByResultId(UUID resultId);
    Optional<AssessmentCbtScoreTransfer> findByTransferKey(String transferKey);
}
