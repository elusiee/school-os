package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record PickupReleaseRequest(
        @NotBlank @Size(max = 80) String credentialId,
        @NotBlank @Size(max = 128) String secret,
        @NotBlank @Pattern(regexp = "(?i)PICKUP_CODE|PICKUP_QR") String releaseMethod,
        @NotNull UUID collectorId,
        @Size(max = 150) String collectorName,
        @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9 _-]*") String collectorVerificationMethod,
        @Size(max = 2000) String notes
) {}
