package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StudentDismissalPreviewRequest(
        @NotBlank @Size(max = 96)
        String token
) {
}
