package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSnapshotQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AssessmentPaperSnapshotQuestionRepository
        extends JpaRepository<AssessmentPaperSnapshotQuestion, UUID> {
    boolean existsByQuestionVersionId(UUID questionVersionId);
}
