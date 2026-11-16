package com.empuci.school_mgt_system.modules.grading.dto.request;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ResultGenerateRequest(
        @NotNull(message = "Term ID is required") UUID termId,
        @NotNull(message = "Class section ID arm is required") UUID classSectionId
) {}