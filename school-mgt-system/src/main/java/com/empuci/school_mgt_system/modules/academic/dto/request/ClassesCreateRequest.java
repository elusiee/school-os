package com.empuci.school_mgt_system.modules.academic.dto.request;
import com.empuci.school_mgt_system.modules.academic.entity.SectionCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record ClassesCreateRequest(
        @NotNull(message = "Section operational category is required")
        SectionCategory sectionCategory,
        @NotBlank(message = "Name is required") @Size(max = 100) String name,
        @NotNull(message = "Sequence index is required") @Min(0) @Max(1000) Integer sequence
) {}