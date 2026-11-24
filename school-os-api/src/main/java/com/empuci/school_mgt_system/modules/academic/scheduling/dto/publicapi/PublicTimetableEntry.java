package com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi;

import java.time.LocalTime;

public record PublicTimetableEntry(
        String classSectionName,
        String subjectName,
        String subjectCode,
        String teacherName,
        String venueName,
        String dayOfWeek,
        String periodName,
        LocalTime startTime,
        LocalTime endTime
) {
}
