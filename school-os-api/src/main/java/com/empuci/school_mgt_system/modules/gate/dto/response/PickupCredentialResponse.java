package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;
public record PickupCredentialResponse(
        String credentialId,
        String credentialType,
        String status,
        Instant expiresAt,
        Instant usedAt,
        Integer attempts,
        UUID studentProfileId,
        String studentName,
        String admissionNumber,
        String collectorName,
        String collectorRelationship,
        String classSectionName,
        UUID authorizationId,
        UUID authorizedCollectorId
) {}
