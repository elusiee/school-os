package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record AssessmentSessionRequest(
        @NotNull UUID subjectId,
        @NotNull LocalDate assessmentDate,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        UUID venueId,
        List<UUID> classSectionIds,
        String notes
) {
}
