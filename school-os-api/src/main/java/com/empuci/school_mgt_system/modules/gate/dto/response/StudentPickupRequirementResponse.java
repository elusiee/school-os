package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.LocalDate;
import java.util.UUID;

public record StudentPickupRequirementResponse(
        boolean required,
        UUID ruleId,
        LocalDate effectiveStartDate,
        LocalDate effectiveEndDate,
        String reason,
        boolean effectivePickupRequired,
        boolean policyEvaluationAvailable,
        boolean ordinaryReleaseBlocked,
        String policyExplanation) {}
