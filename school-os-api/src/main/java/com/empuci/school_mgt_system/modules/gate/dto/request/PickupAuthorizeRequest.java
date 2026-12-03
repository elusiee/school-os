package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.*;

import java.util.UUID;

public record PickupAuthorizeRequest(
        @NotNull UUID studentProfileId,
        @Pattern(regexp = "(?i)SELF|DELEGATED") String authorizationType,
        @Size(max = 150) String collectorName,
        @Size(max = 80) String collectorRelationship,
        @Pattern(regexp = "[+0-9() .-]{7,40}") String collectorPhone,
        @Min(1) @Max(30) Integer validDays
) {}
