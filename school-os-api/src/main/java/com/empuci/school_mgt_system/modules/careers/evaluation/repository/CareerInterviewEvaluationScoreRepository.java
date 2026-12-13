package com.empuci.school_mgt_system.modules.careers.evaluation.repository;

import com.empuci.school_mgt_system.modules.careers.evaluation.entity.CareerInterviewEvaluationScore;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerInterviewEvaluationScoreRepository extends JpaRepository<CareerInterviewEvaluationScore, UUID> {
    List<CareerInterviewEvaluationScore> findByEvaluationId(UUID evaluationId);
    Optional<CareerInterviewEvaluationScore> findByEvaluationIdAndCriterionId(UUID evaluationId, UUID criterionId);
    void deleteByEvaluationId(UUID evaluationId);
}
