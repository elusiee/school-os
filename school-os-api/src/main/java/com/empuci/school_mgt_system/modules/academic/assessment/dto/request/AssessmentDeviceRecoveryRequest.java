package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record AssessmentDeviceRecoveryRequest(
        @NotNull UUID replacementComputerId,
        @NotBlank @Size(max = 43) String studentCardToken,
        @NotBlank @Size(max = 500) String reason
) {
}
