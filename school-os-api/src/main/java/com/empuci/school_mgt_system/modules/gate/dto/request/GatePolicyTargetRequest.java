package com.empuci.school_mgt_system.modules.gate.dto.request;

import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleTargetType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record GatePolicyTargetRequest(
        @NotNull GatePolicyRuleTargetType targetType,
        UUID targetId,
        @Min(0) @Max(120) Short minimumAge,
        @Min(0) @Max(120) Short maximumAge
) {}
