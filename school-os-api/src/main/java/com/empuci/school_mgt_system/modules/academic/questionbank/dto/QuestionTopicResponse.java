package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionTopicKind;

import java.time.Instant;
import java.util.UUID;

public record QuestionTopicResponse(
        UUID id,
        UUID branchId,
        UUID subjectId,
        String name,
        QuestionTopicKind kind,
        Instant createdAt,
        boolean archived
) {}
