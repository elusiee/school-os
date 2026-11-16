package com.empuci.school_mgt_system.modules.academic.timetable.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.util.UUID;

public record TimetableEntryRequest(
        @NotNull UUID classSectionId,
        @NotNull UUID subjectId,
        @NotNull UUID teacherId,
        UUID venueId,
        @NotNull DayOfWeek dayOfWeek,
        @NotNull UUID startPeriodId,
        @NotNull UUID endPeriodId,
        UUID groupId
) {
}
