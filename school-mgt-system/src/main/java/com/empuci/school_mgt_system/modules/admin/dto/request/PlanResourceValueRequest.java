package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PlanResourceValueRequest(
        @NotBlank @Size(max = 80) String value
) {
}
