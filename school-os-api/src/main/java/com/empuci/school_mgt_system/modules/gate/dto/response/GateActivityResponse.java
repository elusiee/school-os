package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record GateActivityResponse(
        UUID id,
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        String eventType,
        Instant eventTime,
        Instant recordedAt,
        UUID gateLocationId,
        UUID recordedByUserId,
        String method,
        String classification,
        String classSectionName
) {}
