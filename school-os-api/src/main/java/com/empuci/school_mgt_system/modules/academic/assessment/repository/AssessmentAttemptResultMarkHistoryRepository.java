package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptResultMarkHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentAttemptResultMarkHistoryRepository
        extends JpaRepository<AssessmentAttemptResultMarkHistory, UUID> {
    List<AssessmentAttemptResultMarkHistory> findByMarkIdOrderByCreatedAtDesc(UUID markId);
}
