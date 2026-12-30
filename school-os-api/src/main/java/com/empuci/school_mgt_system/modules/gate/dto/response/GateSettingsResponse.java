package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.LocalTime;
import java.util.UUID;

public record GateSettingsResponse(
        UUID id,
        UUID branchId,
        LocalTime arrivalStartTime,
        LocalTime expectedArrivalTime,
        Integer gracePeriodMinutes,
        LocalTime dismissalTime,
        Integer earlyDepartureMinutes,
        Boolean pickupVerificationRequired,
        Integer pickupCredentialTtlMinutes,
        Integer pickupCredentialCodeLength,
        Integer pickupCredentialSecretLength,
        Boolean collectorVerificationRequired,
        Boolean parentNotificationsEnabled,
        String exceptionalReleasePolicy,
        LocalTime schoolDayStartTime,
        LocalTime schoolDayEndTime,
        Boolean isActive
) {}
