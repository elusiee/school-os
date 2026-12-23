package com.empuci.school_mgt_system.modules.academic.curriculum.dto.response;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressStatus;

import java.time.Instant;
import java.util.List;

public record ParentCurriculumSchemeResponse(
        String termName,
        String subjectName,
        Instant publishedAt,
        Instant lastUpdatedAt,
        CoverageSummary coverage,
        List<WeekResponse> weeks
) {
    public record CoverageSummary(
            int totalItems,
            int notStartedItems,
            int inProgressItems,
            int pendingItems,
            int completedItems
    ) {
    }

    public record WeekResponse(int order, String label, String description, List<TopicResponse> topics) {
    }

    public record TopicResponse(
            int order,
            String title,
            String description,
            CurriculumProgressStatus progress,
            Instant lastUpdatedAt,
            List<SubtopicResponse> subtopics
    ) {
    }

    public record SubtopicResponse(
            int order,
            String title,
            String description,
            CurriculumProgressStatus progress,
            Instant lastUpdatedAt
    ) {
    }
}
