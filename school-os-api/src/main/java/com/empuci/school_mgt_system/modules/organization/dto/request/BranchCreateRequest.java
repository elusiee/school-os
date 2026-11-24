package com.empuci.school_mgt_system.modules.organization.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BranchCreateRequest(
        @NotBlank(message = "Branch name is required")
        @Size(max = 200)
        String name,
        @Size(max = 500)
        String address,
        @Size(max = 64)
        String timezone,
        @Size(max = 20, message = "Branch code must be at most 20 characters")
        String code
) {

        // Compact constructor to guarantee fallback initialization
        public BranchCreateRequest {
                if (timezone == null || timezone.isBlank()) {
                        timezone = "UTC";
                }
        }
}
