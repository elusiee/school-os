package com.empuci.school_mgt_system.modules.academic.timetable.dto.response;

import java.time.LocalTime;
import java.util.UUID;

public record TimetableEntryResponse(
        UUID id,
        UUID groupId,
        UUID classSectionId,
        String classSectionName,
        UUID subjectId,
        String subjectName,
        String subjectCode,
        UUID teacherId,
        String teacherName,
        UUID venueId,
        String venueName,
        String dayOfWeek,
        UUID startPeriodId,
        String startPeriodName,
        Integer startPeriodSequence,
        LocalTime startTime,
        UUID endPeriodId,
        String endPeriodName,
        Integer endPeriodSequence,
        LocalTime endTime
) {
}
