package com.empuci.school_mgt_system.modules.academic.timetable.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateTimetableRequest(
        @NotBlank @Size(max = 150) String name,
        @NotNull UUID academicSessionId,
        @NotNull UUID termId
) {
}
