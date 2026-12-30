package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ParentGateAuthorizationResponse(
        UUID authorizationId,
        UUID studentProfileId,
        String authorizationType,
        String collectorName,
        String collectorRelationship,
        String collectorPhone,
        String status,
        Instant validFrom,
        Instant expiresAt,
        Instant createdAt,
        Instant cancelledAt,
        boolean credentialAvailable
) {}
