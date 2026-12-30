package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record StudentDismissalConfirmRequest(
        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9_-]{40,64}$", message = "Student card QR token is invalid")
        String token,
        UUID gateLocationId,
        @Size(max = 2000) String notes
) {
}
