package com.empuci.school_mgt_system.modules.academic.timetable.dto.response;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record TimetableVersionResponse(
        UUID id,
        Integer versionNumber,
        String status,
        List<Map<String, Object>> periodSnapshot,
        OffsetDateTime validatedAt,
        OffsetDateTime publishedAt,
        UUID publishedBy,
        String publishedByName,
        OffsetDateTime supersededAt,
        OffsetDateTime createdAt,
        int entryCount
) {
}
