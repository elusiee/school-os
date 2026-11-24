package com.empuci.school_mgt_system.modules.forms.dto.response;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/** {@code answers} is null in the acknowledgement returned right after submitting. */
public record SubmissionResponse(
        UUID id,
        UUID formId,
        int formSchemaVersion,
        UUID submittedBy,
        UUID branchId,
        OffsetDateTime createdAt,
        Map<String, Object> answers
) {
}
