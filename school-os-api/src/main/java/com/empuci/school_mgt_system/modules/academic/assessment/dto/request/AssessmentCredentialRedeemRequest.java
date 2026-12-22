package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssessmentCredentialRedeemRequest(
        @NotBlank @Size(max = 128) String code
) {
}
