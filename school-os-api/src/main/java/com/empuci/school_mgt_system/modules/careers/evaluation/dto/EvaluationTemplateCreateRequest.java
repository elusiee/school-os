package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EvaluationTemplateCreateRequest(
        @NotBlank @Size(max = 255) String name,
        String description
) {}
