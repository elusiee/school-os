package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EvaluationTemplateVersionResponse(
        UUID id,
        UUID templateId,
        int versionNumber,
        String status,
        int scoringScaleMin,
        int scoringScaleMax,
        Instant lockedAt,
        List<EvaluationCriterionDto> criteria
) {}
