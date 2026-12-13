package com.empuci.school_mgt_system.modules.careers.evaluation.repository;

import com.empuci.school_mgt_system.modules.careers.evaluation.entity.CareerEvaluationCriterion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CareerEvaluationCriterionRepository extends JpaRepository<CareerEvaluationCriterion, UUID> {
    List<CareerEvaluationCriterion> findByTemplateVersionIdOrderByDisplayOrderAsc(UUID templateVersionId);
    void deleteByTemplateVersionId(UUID templateVersionId);
}
