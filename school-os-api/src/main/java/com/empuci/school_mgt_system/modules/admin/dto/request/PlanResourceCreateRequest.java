package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PlanResourceCreateRequest(
        @NotBlank @Size(max = 80)
        @Pattern(regexp = "[a-z0-9_]+", message = "Use lowercase letters, numbers and underscores only")
        String code,
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Pattern(regexp = "LIMIT|FLAG") String type,
        @Size(max = 30) String unit,
        @Size(max = 2000) String description,
        @Size(max = 80) String defaultValue
) {
}
