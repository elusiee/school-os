package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record PickupReleaseResponse(
        UUID releaseId,
        UUID gateEventId,
        UUID authorizationId,
        String status,
        String releaseMethod,
        Instant releaseTime
) {}
