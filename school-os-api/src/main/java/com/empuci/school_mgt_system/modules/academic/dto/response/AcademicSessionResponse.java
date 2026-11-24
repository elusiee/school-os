package com.empuci.school_mgt_system.modules.academic.dto.response;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Immutable response projection for academic sessions.
 * Only scalar, publicly-consumable fields are exposed; the organization and
 * terms associations stay behind the service boundary.
 */
public record AcademicSessionResponse(
        UUID id,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        Boolean isCurrent,
        Boolean isArchived
) {}
