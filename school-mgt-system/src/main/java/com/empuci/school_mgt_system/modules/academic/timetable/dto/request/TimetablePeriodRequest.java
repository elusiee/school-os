package com.empuci.school_mgt_system.modules.academic.timetable.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;

public record TimetablePeriodRequest(
        @NotBlank @Size(max = 50) String name,
        @NotNull @Min(1) Integer sequence,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        Boolean isBreak,
        Boolean isActive
) {
}
