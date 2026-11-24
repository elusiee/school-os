package com.empuci.school_mgt_system.modules.academic.scheduling.dto.response;

import java.time.LocalTime;
import java.util.UUID;

public record TimetablePeriodResponse(
        UUID id,
        String name,
        Integer sequence,
        LocalTime startTime,
        LocalTime endTime,
        Boolean isBreak,
        Boolean isActive
) {
}
