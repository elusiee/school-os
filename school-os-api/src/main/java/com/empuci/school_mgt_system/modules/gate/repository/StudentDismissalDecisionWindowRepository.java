package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecisionWindow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StudentDismissalDecisionWindowRepository extends JpaRepository<StudentDismissalDecisionWindow, UUID> {
    List<StudentDismissalDecisionWindow> findAllByDecisionIdOrderByDayOfWeekAscStartTimeAsc(UUID decisionId);
}
