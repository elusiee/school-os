package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperPoolQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentPaperPoolQuestionRepository extends JpaRepository<AssessmentPaperPoolQuestion, UUID> {
    List<AssessmentPaperPoolQuestion> findByPoolIdOrderByQuestionOrder(UUID poolId);
    List<AssessmentPaperPoolQuestion> findByPoolIdInOrderByPoolIdAscQuestionOrderAsc(List<UUID> poolIds);
    void deleteByPoolIdIn(List<UUID> poolIds);
}
