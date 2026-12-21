package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AssessmentPaperSnapshotRepository extends JpaRepository<AssessmentPaperSnapshot, UUID> {
    Optional<AssessmentPaperSnapshot> findByVersionId(UUID versionId);
}
