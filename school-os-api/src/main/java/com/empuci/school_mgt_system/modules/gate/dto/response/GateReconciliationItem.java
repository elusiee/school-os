package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record GateReconciliationItem(
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        String classSectionName,
        Instant lastArrivalAt,
        UUID gateLocationId
) {}
