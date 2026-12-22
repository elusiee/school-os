package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperBuildMode;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentNavigationMode;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSelectionStrategy;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record AssessmentPaperResponse(
        UUID versionId,
        AssessmentPaperBuildMode buildMode,
        UUID templateId,
        String instructions,
        int durationMinutes,
        int maxAttempts,
        AssessmentNavigationMode navigationMode,
        BigDecimal totalMarks,
        List<Section> sections
) {
    public record Section(
            UUID id,
            UUID subjectId,
            UUID classId,
            String title,
            String instructions,
            Integer timeGuidanceMinutes,
            int sectionOrder,
            Integer requiredAnswerCount,
            List<Pool> pools
    ) {}

    public record Pool(
            UUID id,
            String label,
            int poolOrder,
            AssessmentPaperSelectionStrategy selectionStrategy,
            int selectionCount,
            JsonNode blueprint,
            boolean shuffleQuestions,
            boolean shuffleOptions,
            List<Question> fixedQuestions
    ) {}

    public record Question(
            UUID versionId,
            QuestionType questionType,
            BigDecimal marks,
            JsonNode prompt,
            JsonNode options
    ) {}
}
