package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record PickupAuthorizationResponse(
        UUID authorizationId,
        UUID studentProfileId,
        UUID parentUserId,
        String authorizationType,
        String collectorName,
        String collectorRelationship,
        String collectorPhone,
        String status,
        Instant validFrom,
        Instant expiresAt,
        Instant createdAt,
        String credentialCode,
        String credentialSecret,
        UUID authorizedCollectorId
) {}
