package com.empuci.school_mgt_system.modules.assignment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AssignmentRosterEntryResponse(
        UUID studentProfileId,
        String admissionNumber,
        String firstName,
        String lastName,
        String classSectionName,
        String status,
        BigDecimal awardedScore,
        String feedback,
        UUID recordedBy,
        String recordedByName,
        Instant recordedAt
) {}
