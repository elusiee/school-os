package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentIncidentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record AssessmentIncidentRequest(
        UUID candidateId,
        UUID attemptId,
        AssessmentIncidentType incidentType,
        @NotBlank @Size(max = 5000) String observedFacts,
        @Size(max = 2000) String allegation
) {
}
