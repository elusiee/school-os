package com.empuci.school_mgt_system.modules.academic.scheduling.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PublicSettingsResponse(
        UUID branchId,
        boolean publicTimetableEnabled,
        boolean publicShowTeacherNames,
        boolean publicShowRoomNames,
        boolean publicTimetableSearchEngineIndexing,
        boolean publicAssessmentsEnabled,
        boolean publicAssessmentsShowInvigilatorNames,
        boolean publicAssessmentsShowVenues,
        boolean publicAssessmentsSearchEngineIndexing,
        boolean publicFormsEnabled,
        OffsetDateTime updatedAt
) {
}
