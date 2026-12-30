package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecision;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentDismissalDecisionRepository extends JpaRepository<StudentDismissalDecision, UUID> {
    List<StudentDismissalDecision> findAllByAuthorizationId(UUID authorizationId);

    Optional<StudentDismissalDecision> findByAuthorizationIdAndDecisionSource(
            UUID authorizationId, com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionSource decisionSource);
}
