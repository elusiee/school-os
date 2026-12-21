package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import java.math.BigDecimal;
import java.util.Objects;

public record AssessmentMarkingOutcome(
        AssessmentMarkingStatus status,
        BigDecimal awardedMarks,
        BigDecimal maximumMarks) {

    public AssessmentMarkingOutcome {
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(maximumMarks, "maximumMarks is required");
        if (maximumMarks.signum() <= 0) {
            throw new IllegalArgumentException("maximumMarks must be positive");
        }
        if (status == AssessmentMarkingStatus.AUTO_MARKED) {
            Objects.requireNonNull(awardedMarks, "auto-marked outcomes require awardedMarks");
            if (awardedMarks.signum() < 0 || awardedMarks.compareTo(maximumMarks) > 0) {
                throw new IllegalArgumentException("awardedMarks must be between zero and maximumMarks");
            }
        } else if (awardedMarks != null) {
            throw new IllegalArgumentException("Manual-review outcomes cannot contain awardedMarks");
        }
    }
}
