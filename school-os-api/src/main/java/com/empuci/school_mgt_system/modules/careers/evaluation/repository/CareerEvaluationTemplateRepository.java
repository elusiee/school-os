package com.empuci.school_mgt_system.modules.careers.evaluation.repository;

import com.empuci.school_mgt_system.modules.careers.evaluation.entity.CareerEvaluationTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerEvaluationTemplateRepository extends JpaRepository<CareerEvaluationTemplate, UUID> {
    List<CareerEvaluationTemplate> findByOrganizationIdOrderByCreatedAtDesc(UUID orgId);
    Optional<CareerEvaluationTemplate> findByIdAndOrganizationId(UUID id, UUID orgId);
}
