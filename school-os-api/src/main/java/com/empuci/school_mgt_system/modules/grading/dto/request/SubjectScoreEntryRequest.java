package com.empuci.school_mgt_system.modules.grading.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record SubjectScoreEntryRequest(
        @NotNull UUID studentProfileId,
        @NotNull UUID classSectionId,
        @NotNull UUID subjectId,
        @NotNull UUID termId,
        @NotEmpty @Valid List<ScoreEntryRequestItem> scores
) {
    public record ScoreEntryRequestItem(
            @NotNull UUID assessmentConfigId,
            @NotNull @DecimalMin("0.0") BigDecimal scoreEarned
    ) {}
}
