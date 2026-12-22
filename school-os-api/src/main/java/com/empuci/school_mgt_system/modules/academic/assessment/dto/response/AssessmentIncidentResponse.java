package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentIncidentStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentIncidentType;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentIncidentResponse(
        UUID id,
        UUID candidateId,
        UUID attemptId,
        AssessmentIncidentType incidentType,
        AssessmentIncidentStatus status,
        String observedFacts,
        String allegation,
        String outcome,
        UUID reportedBy,
        UUID reportedByDeviceId,
        UUID computerId,
        UUID sourceAttemptEventId,
        OffsetDateTime occurredAt,
        OffsetDateTime resolvedAt
) {
}
