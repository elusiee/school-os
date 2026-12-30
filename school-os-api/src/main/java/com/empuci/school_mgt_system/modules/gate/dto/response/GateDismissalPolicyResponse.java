package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public record GateDismissalPolicyResponse(
        UUID branchId,
        String branchName,
        String timeZone,
        boolean pickupVerificationRequired,
        boolean selfDismissalEnabled,
        boolean parentManagementEnabled,
        boolean schoolManagementEnabled,
        Integer minimumAge,
        Integer maximumAge,
        Set<UUID> eligibleClassIds,
        List<EligibleDismissalClassResponse> eligibleClasses,
        List<DismissalTimeWindowResponse> windows
) {
}
