package com.empuci.school_mgt_system.modules.careers.candidate.dto.response;

public record CareerCandidateAuthResponse(
        String accessToken,
        String refreshToken,
        long expiresInSeconds,
        CareerCandidateProfileResponse candidate
) {}
