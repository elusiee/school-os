package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record AssessmentCandidateCheckInRequest(
        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9_-]{40,64}$", message = "Student card QR token is invalid")
        String studentCardToken,
        @NotNull
        Boolean visualConfirmed
) {}
