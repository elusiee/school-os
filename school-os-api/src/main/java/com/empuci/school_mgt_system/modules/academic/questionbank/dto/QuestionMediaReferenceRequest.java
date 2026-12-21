package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionMediaRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

public record QuestionMediaReferenceRequest(
        @NotNull UUID assetId,
        @NotNull QuestionMediaRole role,
        @PositiveOrZero int sortOrder
) {}
