package com.empuci.school_mgt_system.modules.academic.scheduling.dto.response;

import java.util.UUID;

public record ValidationIssueResponse(
        String code,
        String message,
        String field,
        UUID entityId,
        AssessmentScheduleConflictDetails conflictDetails
) {
    public ValidationIssueResponse(String code, String message, String field, UUID entityId) {
        this(code, message, field, entityId, null);
    }

    public static ValidationIssueResponse of(String code, String message) {
        return new ValidationIssueResponse(code, message, null, null, null);
    }
}
