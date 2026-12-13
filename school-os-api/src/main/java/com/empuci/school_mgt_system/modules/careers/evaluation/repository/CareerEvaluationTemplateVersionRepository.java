package com.empuci.school_mgt_system.modules.careers.evaluation.repository;

import com.empuci.school_mgt_system.modules.careers.evaluation.entity.CareerEvaluationTemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerEvaluationTemplateVersionRepository extends JpaRepository<CareerEvaluationTemplateVersion, UUID> {
    List<CareerEvaluationTemplateVersion> findByTemplateIdOrderByVersionNumberDesc(UUID templateId);
    Optional<CareerEvaluationTemplateVersion> findTopByTemplateIdOrderByVersionNumberDesc(UUID templateId);
    Optional<CareerEvaluationTemplateVersion> findByIdAndTemplateId(UUID id, UUID templateId);
}
