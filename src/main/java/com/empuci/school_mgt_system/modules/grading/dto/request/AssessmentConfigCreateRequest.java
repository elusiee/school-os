package com.empuci.school_mgt_system.modules.grading.dto.request;

import com.empuci.school_mgt_system.modules.grading.dto.AssessmentItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record AssessmentConfigCreateRequest(
        @NotNull(message = "Term ID is required") UUID termId,
        @NotNull(message = "Class level ID is required") UUID classId,
        UUID subjectId,          // one subject (still supported)
        List<UUID> subjectIds,   // many subjects at once; merged with subjectId
        @NotEmpty(message = "At least one assessment configuration item must be provided") @Valid List<AssessmentItem> items
) {}