package com.empuci.school_mgt_system.modules.academic.dto.request;

import com.empuci.school_mgt_system.modules.academic.entity.SectionCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record ClassesPatchRequest(
        @Size(min = 1, max = 100) String name,
        @Min(0) @Max(1000) Integer sequence,
        Boolean isActive,
        SectionCategory sectionCategory) {}
