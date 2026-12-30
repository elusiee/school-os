package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record AssignedAssessmentSessionResponse(
        UUID assessmentId,
        String assessmentName,
        UUID sessionId,
        String subjectName,
        LocalDate assessmentDate,
        LocalTime startTime,
        LocalTime endTime,
        String venueName,
        List<String> classSectionNames
) {
}
