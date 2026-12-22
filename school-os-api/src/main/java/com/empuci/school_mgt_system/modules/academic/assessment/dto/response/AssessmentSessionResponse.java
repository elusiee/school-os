package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record AssessmentSessionResponse(
        UUID id,
        String assessmentName,
        String assessmentType,
        UUID subjectId,
        String subjectName,
        String subjectCode,
        LocalDate assessmentDate,
        LocalTime startTime,
        LocalTime endTime,
        long durationMinutes,
        UUID venueId,
        String venueName,
        String status,
        String notes,
        List<ClassSectionRefResponse> classSections,
        List<AssessmentSessionComponentMappingResponse> componentMappings,
        long candidateCount,
        List<AssessmentInvigilatorResponse> invigilators,
        String statusReason,
        java.time.OffsetDateTime statusChangedAt,
        Integer checkInOpensMinutesBefore,
        Integer lateCheckInMinutesAfter
) {
}
