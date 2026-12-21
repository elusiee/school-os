package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionChangeHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentSessionChangeHistoryRepository
        extends JpaRepository<AssessmentSessionChangeHistory, UUID> {
    List<AssessmentSessionChangeHistory> findBySessionIdOrderByCreatedAtDesc(UUID sessionId);
}
