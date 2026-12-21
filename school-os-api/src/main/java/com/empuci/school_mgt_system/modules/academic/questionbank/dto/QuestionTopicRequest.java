package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionTopicKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record QuestionTopicRequest(
        @NotBlank @Size(max = 160) String name,
        QuestionTopicKind kind,
        UUID subjectId,
        UUID branchId
) {}
