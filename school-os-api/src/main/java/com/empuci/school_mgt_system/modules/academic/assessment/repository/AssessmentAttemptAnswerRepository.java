package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptAnswer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentAttemptAnswerRepository extends JpaRepository<AssessmentAttemptAnswer, UUID> {
    Optional<AssessmentAttemptAnswer> findByAttemptIdAndQuestionNumber(
            UUID attemptId, int questionNumber);
    List<AssessmentAttemptAnswer> findByAttemptIdOrderByQuestionNumberAsc(UUID attemptId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select a from AssessmentAttemptAnswer a
        where a.attemptId = :attemptId and a.questionNumber = :questionNumber
        """)
    Optional<AssessmentAttemptAnswer> findForUpdate(
            @Param("attemptId") UUID attemptId,
            @Param("questionNumber") int questionNumber);
}
