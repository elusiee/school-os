package com.empuci.school_mgt_system.modules.careers.candidate.dto.request;

import jakarta.validation.constraints.Size;

public record CareerCandidateProfileUpdateRequest(
        @Size(max = 50) String phone,
        @Size(max = 255) String headline,
        @Size(max = 255) String location,
        @Size(max = 4000) String bio
) {}
