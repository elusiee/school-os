package com.empuci.school_mgt_system.modules.academic.scheduling.dto.response;

import java.time.OffsetDateTime;
import java.util.List;

public record ScheduleValidationResponse(
        boolean valid,
        List<ValidationIssueResponse> errors,
        List<ValidationIssueResponse> warnings,
        OffsetDateTime validatedAt
) {
}
