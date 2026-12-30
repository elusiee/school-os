package com.empuci.school_mgt_system.modules.gate.dto.response;

import com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipStatus;

import java.util.List;
import java.util.UUID;

public record GateParentRelationshipReconciliationResponse(
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        GateParentRelationshipStatus status,
        List<GateParentRelationshipCandidateResponse> candidates) {}
