package com.empuci.school_mgt_system.modules.careers.candidate.dto.response;

import java.util.UUID;

public record CareerCandidateProfileResponse(
        UUID candidateId,
        String email,
        String firstName,
        String lastName,
        String phone,
        String headline,
        String location,
        String bio,
        boolean emailVerified
) {}
