package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public record GateDismissalPolicyUpdateRequest(
        @NotNull Boolean selfDismissalEnabled,
        @NotNull Boolean parentManagementEnabled,
        @NotNull Boolean schoolManagementEnabled,
        @Min(0) @Max(120) Integer minimumAge,
        @Min(0) @Max(120) Integer maximumAge,
        Set<@NotNull UUID> eligibleClassIds,
        List<@Valid DismissalTimeWindowRequest> windows
) {
    @AssertTrue(message = "The minimum age must not exceed the maximum age")
    public boolean hasValidAgeRange() {
        return minimumAge == null || maximumAge == null || minimumAge <= maximumAge;
    }

    @AssertTrue(message = "An enabled self-dismissal policy needs at least one permitted time window")
    public boolean hasWindowsWhenEnabled() {
        return !Boolean.TRUE.equals(selfDismissalEnabled) || (windows != null && !windows.isEmpty());
    }
}
