package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CurriculumQuestionContextRequest(
        @NotNull UUID revisionId,
        @NotNull UUID weekId,
        @NotNull UUID itemId,
        UUID academicSessionId,
        UUID termId
) {
    public CurriculumQuestionContextRequest(UUID revisionId, UUID weekId, UUID itemId) {
        this(revisionId, weekId, itemId, null, null);
    }
}
