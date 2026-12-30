package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record GateCampusEntryResponse(
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        String eventType,
        Instant eventTime,
        String classification,
        String presenceStatus,
        String photoUrl,
        String classSectionName,
        boolean pickupVerificationRequired,
        boolean effectivePickupRequired,
        boolean ordinaryReleaseBlocked,
        boolean policyEvaluationAvailable,
        String policyExplanation
) {}
