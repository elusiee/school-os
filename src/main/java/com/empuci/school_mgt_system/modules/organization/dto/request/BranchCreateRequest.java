package com.empuci.school_mgt_system.modules.organization.dto.request;

import jakarta.validation.constraints.NotBlank;

public record BranchCreateRequest(
        @NotBlank(message = "Branch name is required")
        String name,
        String address,
        String timezone
) {

        // Compact constructor to guarantee fallback initialization
        public BranchCreateRequest {
                if (timezone == null || timezone.isBlank()) {
                        timezone = "UTC";
                }
        }
}
