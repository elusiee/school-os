package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.Size;

public record AdminPasswordResetRequest(
        @Size(min = 8, max = 128) String newPassword
) {}
