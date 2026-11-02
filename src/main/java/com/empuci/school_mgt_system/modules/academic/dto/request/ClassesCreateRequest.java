package com.empuci.school_mgt_system.modules.academic.dto.request;
import com.empuci.school_mgt_system.modules.academic.entity.SectionCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ClassesCreateRequest(
        @NotNull(message = "Section operational category is required")
        SectionCategory sectionCategory,
        @NotBlank(message = "Name is required") String name,
        @NotNull(message = "Sequence index is required") Integer sequence
) {}