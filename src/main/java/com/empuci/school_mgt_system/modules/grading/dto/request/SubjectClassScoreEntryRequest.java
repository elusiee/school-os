package com.empuci.school_mgt_system.modules.grading.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record SubjectClassScoreEntryRequest(
        @NotNull UUID classSectionId,
        @NotNull UUID subjectId,
        @NotNull UUID termId,
        @NotEmpty @Size(max = 300) @Valid List<StudentEntry> students
) {
    public record StudentEntry(
            @NotNull UUID studentProfileId,
            @NotEmpty @Valid List<SubjectScoreEntryRequest.ScoreEntryRequestItem> scores
    ) {}
}
