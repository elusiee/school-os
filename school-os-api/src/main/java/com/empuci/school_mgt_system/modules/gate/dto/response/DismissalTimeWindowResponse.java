package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.LocalTime;

public record DismissalTimeWindowResponse(
        int dayOfWeek,
        LocalTime startTime,
        LocalTime endTime
) {
}
