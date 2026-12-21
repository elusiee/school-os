package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record QuestionImportConfirmRequest(
        @NotEmpty @Size(max = 500) List<@Valid RowDecision> decisions
) {
    public record RowDecision(
            @Positive int rowNumber,
            @NotNull QuestionImportDecision decision
    ) {}
}
