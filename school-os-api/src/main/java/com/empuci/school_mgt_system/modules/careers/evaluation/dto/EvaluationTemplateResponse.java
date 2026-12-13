package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EvaluationTemplateResponse(
        UUID id,
        String name,
        String description,
        String status,
        UUID branchId,
        Instant createdAt,
        Instant updatedAt,
        List<EvaluationTemplateVersionResponse> versions
) {}
