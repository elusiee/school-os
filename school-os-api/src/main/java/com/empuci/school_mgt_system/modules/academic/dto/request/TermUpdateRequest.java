package com.empuci.school_mgt_system.modules.academic.dto.request;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Partial edit of a term. Omitted fields remain unchanged. */
public record TermUpdateRequest(
        @Size(min = 1, max = 50) String name,
        LocalDate startDate,
        LocalDate endDate,
        Integer sequence
) {}
