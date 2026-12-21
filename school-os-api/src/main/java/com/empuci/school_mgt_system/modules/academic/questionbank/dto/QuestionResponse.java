package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionShareScope;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record QuestionResponse(
        UUID id,
        UUID ownerUserId,
        UUID originalAuthorId,
        QuestionShareScope shareScope,
        UUID branchId,
        boolean archived,
        int versionNumber,
        UUID versionId,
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
        QuestionVersionStatus versionStatus,
        UUID versionAuthorId,
        UUID submittedBy,
        Instant submittedAt,
        UUID reviewedBy,
        Instant reviewedAt,
        String reviewNote,
        Instant createdAt,
        Instant updatedAt
) {}
