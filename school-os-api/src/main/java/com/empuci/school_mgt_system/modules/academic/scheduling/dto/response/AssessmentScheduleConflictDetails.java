package com.empuci.school_mgt_system.modules.academic.scheduling.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record AssessmentScheduleConflictDetails(
        String resourceType,
        String resourceName,
        List<Session> sessions,
        Integer overlappingCandidateCount,
        List<RelatedSchedule> relatedSchedules
) {
    public AssessmentScheduleConflictDetails {
        sessions = sessions == null ? List.of() : List.copyOf(sessions);
        relatedSchedules = relatedSchedules == null ? List.of() : List.copyOf(relatedSchedules);
    }

    public AssessmentScheduleConflictDetails(String resourceType, String resourceName,
                                             List<Session> sessions,
                                             Integer overlappingCandidateCount) {
        this(resourceType, resourceName, sessions, overlappingCandidateCount, List.of());
    }

    public record Session(
            UUID sessionId,
            String assessmentName,
            String subjectName,
            LocalDate assessmentDate,
            LocalTime startTime,
            LocalTime endTime,
            List<String> classSections,
            String venueName
    ) {
        public Session {
            classSections = classSections == null ? List.of() : List.copyOf(classSections);
        }
    }

    public record RelatedSchedule(
            UUID scheduleId,
            String scheduleType,
            String name,
            String subjectName,
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime,
            List<String> classSections,
            String venueName
    ) {
        public RelatedSchedule {
            classSections = classSections == null ? List.of() : List.copyOf(classSections);
        }
    }
}
