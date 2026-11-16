package com.empuci.school_mgt_system.modules.academic.timetable.dto.request;

import jakarta.validation.constraints.Size;

public record UpdateTimetableRequest(
        @Size(max = 150) String name
) {
}
