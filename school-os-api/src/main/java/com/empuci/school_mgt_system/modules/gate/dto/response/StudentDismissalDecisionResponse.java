package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record StudentDismissalDecisionResponse(
        String source,
        String status,
        LocalDate effectiveStartDate,
        LocalDate effectiveEndDate,
        List<DismissalTimeWindowResponse> windows,
        String reason,
        Instant decidedAt
) {
}
