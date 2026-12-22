package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentIncident;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentIncidentStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentIncidentType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentIncidentRepository extends JpaRepository<AssessmentIncident, UUID> {
    List<AssessmentIncident> findBySessionIdAndStatusOrderByOccurredAtDesc(
            UUID sessionId, AssessmentIncidentStatus status);
    List<AssessmentIncident> findBySessionIdOrderByOccurredAtDesc(UUID sessionId);
    boolean existsByAttemptIdAndIncidentTypeAndStatusIn(
            UUID attemptId, AssessmentIncidentType incidentType, List<AssessmentIncidentStatus> statuses);
}
