package com.empuci.school_mgt_system.modules.grading.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Whitelisted response projection for a student's assessment score.
 * Related entities are exposed as lightweight summaries so no lazy
 * association is serialized after the transaction closes.
 */
public record StudentScoreResponse(
        UUID id,
        BigDecimal scoreEarned,
        UUID recordedBy,
        Instant recordedAt,
        Instant updatedAt,
        Boolean submitted,
        StudentRef studentProfile,
        AssessmentConfigRef assessmentConfig,
        Ref classSection
) {
    public record StudentRef(UUID id, String admissionNumber) {}
    public record AssessmentConfigRef(UUID id, String name, BigDecimal maxScore) {}
    public record Ref(UUID id, String name) {}
}
