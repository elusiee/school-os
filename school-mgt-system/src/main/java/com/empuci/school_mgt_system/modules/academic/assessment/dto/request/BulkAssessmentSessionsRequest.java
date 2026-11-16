package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BulkAssessmentSessionsRequest(
        @NotEmpty List<@Valid AssessmentSessionRequest> sessions
) {
}
