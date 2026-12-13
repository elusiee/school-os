package com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record PublicTimetableResponse(
        String schoolName,
        String branchName,
        UUID academicSessionId,
        String academicSessionName,
        UUID termId,
        String termName,
        OffsetDateTime generatedAt,
        boolean searchEngineIndexing,
        List<PublicTimetablePeriod> periods,
        List<PublicTimetableEntry> entries,
        List<PublicScheduleOption> availableOptions
) {
}
