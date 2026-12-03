package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record GateMovementRequest(
        @NotNull(message = "Student profile ID is required") UUID studentProfileId,
        UUID gateLocationId,
        @Pattern(regexp = "(?i)MANUAL|QR|CARD|OTHER") String method,
        @Size(max = 2000) String notes
) {}
