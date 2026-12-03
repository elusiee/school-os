package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record PickupExceptionalReleaseRequest(
        @NotNull UUID authorizationId,
        @NotNull UUID collectorId,
        @NotBlank @Size(max = 150) String collectorName,
        @NotBlank @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9 _-]+") String collectorVerificationMethod,
        @NotBlank @Size(max = 2000) String reason
) {}
