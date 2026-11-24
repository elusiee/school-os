package com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi;

import java.time.LocalTime;

public record PublicTimetablePeriod(
        String name,
        Integer sequence,
        LocalTime startTime,
        LocalTime endTime,
        boolean isBreak
) {
}
