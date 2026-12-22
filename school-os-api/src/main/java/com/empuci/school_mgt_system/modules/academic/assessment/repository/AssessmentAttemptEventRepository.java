package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AssessmentAttemptEventRepository extends JpaRepository<AssessmentAttemptEvent, UUID> {
}
