package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssessmentCredentialRedeemRequest(
        @NotBlank @Size(max = 43) String code,
        boolean practiceMode
) {
    public AssessmentCredentialRedeemRequest(String code) {
        this(code, false);
    }
}
