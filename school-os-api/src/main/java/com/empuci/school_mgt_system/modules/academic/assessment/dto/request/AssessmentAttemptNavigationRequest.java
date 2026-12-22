package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.Positive;

public record AssessmentAttemptNavigationRequest(
        @Positive int questionNumber
) {
}
