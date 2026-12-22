package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record AssessmentDeviceLeaseRequest(
        @NotNull UUID candidateId,
        @Size(max = 500) String reason
) {
}
