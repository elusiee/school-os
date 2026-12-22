package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AssessmentAttemptResultRepository extends JpaRepository<AssessmentAttemptResult, UUID> {
    Optional<AssessmentAttemptResult> findByAttemptId(UUID attemptId);
    Optional<AssessmentAttemptResult> findByAttemptIdAndOrganizationIdAndBranchId(
            UUID attemptId, UUID organizationId, UUID branchId);
}
