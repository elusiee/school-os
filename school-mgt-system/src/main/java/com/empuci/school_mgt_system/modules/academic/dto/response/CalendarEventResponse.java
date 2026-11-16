package com.empuci.school_mgt_system.modules.academic.dto.response;

import java.time.LocalDate;
import java.util.UUID;

public record CalendarEventResponse(
        UUID id,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        Boolean isSchoolClosed,
        Ref organization,
        Ref branch
) {
    public record Ref(UUID id, String name) {}
}