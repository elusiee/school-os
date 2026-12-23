package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionShareScope;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record QuestionUpsertRequest(
        @NotNull QuestionType questionType,
        @NotNull UUID subjectId,
        UUID classId,
        @NotNull @DecimalMin(value = "0.01") BigDecimal maxMarks,
        @Size(max = 80) String difficulty,
        @NotNull JsonNode prompt,
        JsonNode options,
        JsonNode answerKey,
        JsonNode markingRules,
        @Size(max = 30) Set<@Size(max = 50) String> tags,
        @Size(max = 20) Set<UUID> topicIds,
        @Size(max = 20) List<@Valid QuestionMediaReferenceRequest> media,
        QuestionShareScope shareScope,
        UUID branchId,
        boolean publishShared,
        @Valid CurriculumQuestionContextRequest curriculumContext
) {
    public QuestionUpsertRequest(
            QuestionType questionType,
            UUID subjectId,
            UUID classId,
            BigDecimal maxMarks,
            String difficulty,
            JsonNode prompt,
            JsonNode options,
            JsonNode answerKey,
            JsonNode markingRules,
            Set<String> tags,
            Set<UUID> topicIds,
            List<QuestionMediaReferenceRequest> media,
            QuestionShareScope shareScope,
            UUID branchId,
            boolean publishShared
    ) {
        this(questionType, subjectId, classId, maxMarks, difficulty, prompt, options, answerKey,
                markingRules, tags, topicIds, media, shareScope, branchId, publishShared, null);
    }
}
