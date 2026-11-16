package com.empuci.school_mgt_system.modules.academic.timetable.dto.response;

import java.util.List;

public record TimetableVersionDetailResponse(
        TimetableVersionResponse version,
        List<TimetableEntryResponse> entries
) {
}
