package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public record DismissalTimeWindowRequest(
        @NotNull @Min(1) @Max(7) Integer dayOfWeek,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime
) {
    public boolean isValidWindow() {
        return dayOfWeek != null
                && dayOfWeek >= 1
                && dayOfWeek <= 7
                && startTime != null
                && endTime != null
                && startTime.isBefore(endTime);
    }

}
