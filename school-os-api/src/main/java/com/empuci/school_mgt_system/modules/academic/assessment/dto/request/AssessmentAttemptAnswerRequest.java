package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record AssessmentAttemptAnswerRequest(
        @Positive int questionNumber,
        @NotNull UUID questionVersionId,
        @NotNull Map<String, Object> answer,
        @PositiveOrZero long syncVersion,
        OffsetDateTime clientUpdatedAt
) {
}
