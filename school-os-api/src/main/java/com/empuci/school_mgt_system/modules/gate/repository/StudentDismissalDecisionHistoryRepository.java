package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecisionHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StudentDismissalDecisionHistoryRepository extends JpaRepository<StudentDismissalDecisionHistory, UUID> {
    List<StudentDismissalDecisionHistory> findAllByAuthorizationIdOrderByRecordedAtDesc(UUID authorizationId);
}
