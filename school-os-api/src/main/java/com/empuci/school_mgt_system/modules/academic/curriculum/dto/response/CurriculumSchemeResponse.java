package com.empuci.school_mgt_system.modules.academic.curriculum.dto.response;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CurriculumSchemeResponse(
        UUID id,
        UUID revisionId,
        int revisionNumber,
        CurriculumSchemeStatus status,
        UUID academicSessionId,
        UUID termId,
        UUID classId,
        UUID subjectId,
        Instant publishedAt,
        List<WeekResponse> weeks
) {
    public record WeekResponse(
            UUID id,
            int order,
            String label,
            String description,
            List<TopicResponse> topics
    ) {
    }

    public record TopicResponse(
            UUID id,
            int order,
            String title,
            String description,
            String teachingNotes,
            List<SubtopicResponse> subtopics
    ) {
    }

    public record SubtopicResponse(
            UUID id,
            int order,
            String title,
            String description,
            String teachingNotes
    ) {
    }
}
