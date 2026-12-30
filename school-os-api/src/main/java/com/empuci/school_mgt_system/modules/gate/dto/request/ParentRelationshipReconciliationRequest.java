package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ParentRelationshipReconciliationRequest(
        UUID resolvedParentUserId,
        @NotBlank @Size(max = 2000) String reason
) {}
