package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptResultMark;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentAttemptResultMarkRepository extends JpaRepository<AssessmentAttemptResultMark, UUID> {
    List<AssessmentAttemptResultMark> findByResultIdOrderByQuestionNumberAsc(UUID resultId);
    java.util.Optional<AssessmentAttemptResultMark> findByResultIdAndQuestionNumber(
            UUID resultId, int questionNumber);
}
