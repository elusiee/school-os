package com.empuci.school_mgt_system.modules.finance.dto.request;

import jakarta.validation.constraints.NotBlank;

public record ManualVerifyRequest(
        @NotBlank(message = "A detailed accountant audit note explaining the manual deposit validation is required")
        String note
) {}
