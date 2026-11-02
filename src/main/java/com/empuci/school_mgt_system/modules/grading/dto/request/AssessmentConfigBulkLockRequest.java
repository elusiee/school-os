package com.empuci.school_mgt_system.modules.grading.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record AssessmentConfigBulkLockRequest(
        @NotNull(message = "Term ID is required") UUID termId,
        @NotNull(message = "Class ID is required") UUID classId,
        UUID subjectId   // null = every subject of the class
) {}
