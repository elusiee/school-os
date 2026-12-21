package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentPaperTemplateResponse(
        UUID id,
        String name,
        JsonNode template,
        boolean defaultTemplate,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
