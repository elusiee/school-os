package com.empuci.school_mgt_system.modules.grading.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record AssessmentConfigUpdateRequest(
        String name,
        BigDecimal weightPercentage,
        BigDecimal maxScore,
        Integer sequence,
        UUID termId,
        UUID subjectId,
        UUID classId,
        UUID academicSessionId
) {}
