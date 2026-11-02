package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;

public record PlatformPaymentVerifyRequest(
        @NotBlank String providerReference,
        String notes
) {}