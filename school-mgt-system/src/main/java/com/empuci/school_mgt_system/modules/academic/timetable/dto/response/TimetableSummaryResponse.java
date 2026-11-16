package com.empuci.school_mgt_system.modules.academic.timetable.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TimetableSummaryResponse(
        UUID id,
        String name,
        UUID organizationId,
        UUID branchId,
        UUID academicSessionId,
        String academicSessionName,
        UUID termId,
        String termName,
        UUID activeVersionId,
        UUID draftVersionId,
        int versionCount,
        OffsetDateTime createdAt
) {
}
