package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record StudentDismissalSuspensionResponse(
        UUID id,
        String status,
        String reason,
        UUID suspendedBy,
        Instant suspendedAt,
        LocalDate suspendedThrough,
        UUID reinstatedBy,
        Instant reinstatedAt,
        String reinstatementReason
) {
}
