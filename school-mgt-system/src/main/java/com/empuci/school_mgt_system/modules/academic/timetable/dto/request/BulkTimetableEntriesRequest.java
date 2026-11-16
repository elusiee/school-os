package com.empuci.school_mgt_system.modules.academic.timetable.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BulkTimetableEntriesRequest(
        @NotEmpty List<@Valid TimetableEntryRequest> entries
) {
}
