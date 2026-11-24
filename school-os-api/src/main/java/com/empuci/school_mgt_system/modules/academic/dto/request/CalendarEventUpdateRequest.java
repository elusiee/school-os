package com.empuci.school_mgt_system.modules.academic.dto.request;

import java.time.LocalDate;
import java.util.UUID;
import jakarta.validation.constraints.Size;

public record CalendarEventUpdateRequest(
        @Size(min = 1, max = 200) String name,
        LocalDate startDate,
        LocalDate endDate,
        Boolean isSchoolClosed,
        UUID branchId
) {}
