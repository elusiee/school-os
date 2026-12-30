package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

import java.time.LocalTime;

public record GateSettingsUpdateRequest(
        LocalTime arrivalStartTime,
        LocalTime expectedArrivalTime,
        @Min(0) @Max(180) Integer gracePeriodMinutes,
        LocalTime dismissalTime,
        @Min(0) @Max(360) Integer earlyDepartureMinutes,
        Boolean pickupVerificationRequired,
        @Min(1) @Max(1440) Integer pickupCredentialTtlMinutes,
        @Min(6) @Max(12) Integer pickupCredentialCodeLength,
        @Min(6) @Max(12) Integer pickupCredentialSecretLength,
        Boolean collectorVerificationRequired,
        Boolean parentNotificationsEnabled,
        @Pattern(regexp = "STAFF_ONLY") String exceptionalReleasePolicy,
        LocalTime schoolDayStartTime,
        LocalTime schoolDayEndTime,
        Boolean isActive
) {}
