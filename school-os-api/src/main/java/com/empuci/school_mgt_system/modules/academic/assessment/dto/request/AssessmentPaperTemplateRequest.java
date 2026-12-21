package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

public record AssessmentPaperTemplateRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull JsonNode template,
        boolean defaultTemplate
) {
}
