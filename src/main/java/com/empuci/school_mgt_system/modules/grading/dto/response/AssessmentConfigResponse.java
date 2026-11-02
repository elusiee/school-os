package com.empuci.school_mgt_system.modules.grading.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record AssessmentConfigResponse(
        UUID id,
        String name,
        BigDecimal weightPercentage,
        BigDecimal maxScore,
        Integer sequence,
        Boolean isLocked,

        UUID termId,
        String termName,

        UUID subjectId,
        String subjectName,

        UUID classId,
        String className,

        UUID branchId,
        UUID organizationId,
        UUID academicSessionId
) {}
