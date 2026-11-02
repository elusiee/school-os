package com.empuci.school_mgt_system.modules.academic.dto.request;

import java.time.LocalDate;
import java.util.UUID;

public record CalendarEventUpdateRequest(
        String name,
        LocalDate startDate,
        LocalDate endDate,
        Boolean isSchoolClosed,
        UUID branchId
) {}
