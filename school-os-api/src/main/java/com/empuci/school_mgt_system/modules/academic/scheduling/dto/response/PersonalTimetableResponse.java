package com.empuci.school_mgt_system.modules.academic.scheduling.dto.response;

import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableEntryResponse;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record PersonalTimetableResponse(
        UUID timetableId,
        String timetableName,
        UUID classSectionId,
        String classSectionName,
        String termName,
        UUID versionId,
        Integer versionNumber,
        OffsetDateTime publishedAt,
        List<Map<String, Object>> periods,
        List<TimetableEntryResponse> entries
) {
}
