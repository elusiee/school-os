package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record AssessmentAttemptEventRequest(
        @NotBlank @Size(max = 40) String eventType,
        Map<String, Object> details
) {
}
