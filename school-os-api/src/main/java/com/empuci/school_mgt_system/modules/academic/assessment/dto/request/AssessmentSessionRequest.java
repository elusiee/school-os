package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.List;
import java.util.UUID;

public record AssessmentSessionRequest(
        @NotNull UUID subjectId,
        @NotNull LocalDate assessmentDate,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        UUID venueId,
        List<UUID> classSectionIds,
        String notes,
        Map<UUID, UUID> assessmentConfigIdsByClassSectionId,
        @Min(0) @Max(1440) Integer checkInOpensMinutesBefore,
        @Min(0) @Max(120) Integer lateCheckInMinutesAfter
) {
    public AssessmentSessionRequest(
            UUID subjectId,
            LocalDate assessmentDate,
            LocalTime startTime,
            LocalTime endTime,
            UUID venueId,
            List<UUID> classSectionIds,
            String notes,
            Map<UUID, UUID> assessmentConfigIdsByClassSectionId
    ) {
        this(subjectId, assessmentDate, startTime, endTime, venueId, classSectionIds, notes,
                assessmentConfigIdsByClassSectionId, null, null);
    }

    public AssessmentSessionRequest(
            UUID subjectId,
            LocalDate assessmentDate,
            LocalTime startTime,
            LocalTime endTime,
            UUID venueId,
            List<UUID> classSectionIds,
            String notes
    ) {
        this(subjectId, assessmentDate, startTime, endTime, venueId, classSectionIds, notes,
                null, null, null);
    }
}
