package com.empuci.school_mgt_system.modules.academic.dto.request;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Partial edit of an academic session. Omitted fields remain unchanged. */
public record AcademicSessionUpdateRequest(
        @Size(min = 1, max = 100) String name,
        LocalDate startDate,
        LocalDate endDate
) {}
