package com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record PublicAssessmentSession(
        String subjectName,
        String subjectCode,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        String venueName,
        List<String> invigilatorNames,
        List<String> classSectionNames
) {
}
