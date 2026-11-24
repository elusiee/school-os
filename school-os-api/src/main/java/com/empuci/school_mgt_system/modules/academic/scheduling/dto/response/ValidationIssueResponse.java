package com.empuci.school_mgt_system.modules.academic.scheduling.dto.response;

import java.util.List;
import java.util.UUID;

public record ValidationIssueResponse(
        String code,
        String message,
        String field,
        UUID entityId
) {
    public static ValidationIssueResponse of(String code, String message) {
        return new ValidationIssueResponse(code, message, null, null);
    }
}
