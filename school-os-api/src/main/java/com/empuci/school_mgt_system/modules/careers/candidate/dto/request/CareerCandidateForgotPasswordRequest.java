package com.empuci.school_mgt_system.modules.careers.candidate.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CareerCandidateForgotPasswordRequest(
        @NotBlank @Email @Size(max = 320) String email
) {}
