package com.empuci.school_mgt_system.modules.academic.dto.request;

import java.util.UUID;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record ClassSectionPatchRequest(
        @Size(min = 1, max = 100) String name,
        UUID classTeacherId,
        @Min(1) @Max(1000) Integer capacity,
        Boolean isActive) {}
