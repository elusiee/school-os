package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssessmentDeviceEnrollmentRequest(
        @NotBlank @Size(max = 128) String oneTimeCode
) {
}
