package com.empuci.school_mgt_system.modules.gate.dto.response;

import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseMethod;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseStatus;
import java.time.Instant;
import java.util.UUID;

public record PickupReleaseReportRow(
        UUID releaseId,
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        String classSectionName,
        GateEventType releaseType,
        PickupReleaseStatus status,
        String collectorName,
        String collectorRelationship,
        String collectorVerificationMethod,
        PickupReleaseMethod releaseMethod,
        Instant releaseTime,
        UUID gateLocationId,
        UUID recordedByUserId
) {}
