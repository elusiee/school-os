package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ManualStudentDepartureRequest(
        @NotNull UUID studentProfileId,
        UUID gateLocationId,
        @NotBlank @Size(max = 2000) String reason
) {}
