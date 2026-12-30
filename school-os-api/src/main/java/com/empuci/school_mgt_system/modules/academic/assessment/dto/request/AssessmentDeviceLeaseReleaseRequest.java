package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssessmentDeviceLeaseReleaseRequest(
        @NotBlank @Size(max = 500) String reason
) {}
