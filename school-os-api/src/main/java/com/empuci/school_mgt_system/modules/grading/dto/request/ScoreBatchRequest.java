package com.empuci.school_mgt_system.modules.grading.dto.request;

import com.empuci.school_mgt_system.modules.grading.dto.ScoreEntry;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record ScoreBatchRequest(
        @NotNull(message = "Assessment configuration rule ID is required") UUID assessmentConfigId,
        @NotNull(message = "Class section arm ID is required") UUID classSectionId,
        @NotEmpty(message = "Score array cannot be empty") List<ScoreEntry> scores
) {}