package com.empuci.school_mgt_system.modules.careers.candidate.dto.request;

import jakarta.validation.constraints.NotBlank;

public record CareerCandidateRefreshRequest(@NotBlank String refreshToken) {}
