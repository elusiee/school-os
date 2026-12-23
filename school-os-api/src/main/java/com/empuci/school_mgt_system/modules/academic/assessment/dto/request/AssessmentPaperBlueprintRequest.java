package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record AssessmentPaperBlueprintRequest(
        UUID classId,
        @Size(max = 20) List<UUID> topicIds,
        @Size(max = 80) String difficulty,
        QuestionType questionType,
        @DecimalMin("0.01") BigDecimal minimumMarks,
        @DecimalMin("0.01") BigDecimal maximumMarks,
        UUID curriculumRevisionId,
        UUID curriculumWeekId,
        UUID curriculumItemId
) {
    public AssessmentPaperBlueprintRequest(
            UUID classId,
            List<UUID> topicIds,
            String difficulty,
            QuestionType questionType,
            BigDecimal minimumMarks,
            BigDecimal maximumMarks
    ) {
        this(classId, topicIds, difficulty, questionType, minimumMarks, maximumMarks, null, null, null);
    }
}
