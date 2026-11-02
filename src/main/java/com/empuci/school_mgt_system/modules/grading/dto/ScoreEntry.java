package com.empuci.school_mgt_system.modules.grading.dto;
import java.math.BigDecimal;
import java.util.UUID;
import jakarta.validation.constraints.NotNull;

public record ScoreEntry(
        @NotNull(message = "Student profile ID is required") UUID studentProfileId,
        @NotNull(message = "Score earned is required") BigDecimal scoreEarned
) {}