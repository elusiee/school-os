package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ParentGateSummaryResponse(
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        String classSectionName,
        String branchName,
        String presenceStatus,
        Instant arrivalAt,
        Instant departureAt,
        String arrivalClassification,
        Instant lastMovementAt,
        String branchTimezone,
        String photoUrl
) {}
