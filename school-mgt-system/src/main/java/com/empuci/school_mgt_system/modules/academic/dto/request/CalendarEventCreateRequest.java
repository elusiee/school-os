package com.empuci.school_mgt_system.modules.academic.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;
import jakarta.validation.constraints.Size;

public record CalendarEventCreateRequest(
        @NotBlank(message = "Event name/reason description is required") @Size(max = 200) String name,
        @NotNull(message = "Start date is required") LocalDate startDate,
        @NotNull(message = "End date is required") LocalDate endDate,
        Boolean isSchoolClosed,
        UUID branchId
) {}
