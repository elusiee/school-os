package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssessmentCandidateIdentityPreviewRequest(
        @NotBlank @Size(max = 64) String studentCardToken
) {}
