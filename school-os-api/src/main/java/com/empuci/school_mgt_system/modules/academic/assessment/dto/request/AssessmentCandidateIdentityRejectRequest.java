package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssessmentCandidateIdentityRejectRequest(
        @NotNull UUID candidateId
) {}
