package com.empuci.school_mgt_system.modules.careers.evaluation.repository;

import com.empuci.school_mgt_system.modules.careers.evaluation.entity.CareerInterviewEvaluation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerInterviewEvaluationRepository extends JpaRepository<CareerInterviewEvaluation, UUID> {
    List<CareerInterviewEvaluation> findByInterviewId(UUID interviewId);
    boolean existsByInterviewId(UUID interviewId);
    Optional<CareerInterviewEvaluation> findByInterviewIdAndAssessorUserId(UUID interviewId, UUID assessorUserId);
    boolean existsByTemplateVersionId(UUID templateVersionId);
}
