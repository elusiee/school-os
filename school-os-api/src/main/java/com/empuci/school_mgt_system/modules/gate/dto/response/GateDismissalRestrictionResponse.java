package com.empuci.school_mgt_system.modules.gate.dto.response;

import com.empuci.school_mgt_system.modules.gate.dto.request.GatePolicyTargetRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record GateDismissalRestrictionResponse(
        UUID id,
        String scope,
        String status,
        LocalDate effectiveStartDate,
        LocalDate effectiveEndDate,
        Map<String, Object> expression,
        List<GatePolicyTargetRequest> targets,
        String reason
) {}
