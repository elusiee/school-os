package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.NotNull;

public record ResetPasswordRequest(
        @NotNull
        String token,
        @NotNull
        String newPassword
) {
}
