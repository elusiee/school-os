package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidatePaper;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AssessmentCandidatePaperRepository extends JpaRepository<AssessmentCandidatePaper, UUID> {
    Optional<AssessmentCandidatePaper> findByCandidateId(UUID candidateId);
    long countBySnapshotId(UUID snapshotId);
}
