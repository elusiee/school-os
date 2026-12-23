package com.empuci.school_mgt_system.modules.grading.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CbtTransferReconciliationRequest(
        @NotBlank @Size(max = 2000) String reason
) {}
