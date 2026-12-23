package com.empuci.school_mgt_system.modules.grading.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CbtTransferStatusResponse(
        UUID attemptId,
        UUID resultId,
        String status,
        UUID studentScoreId,
        UUID assessmentConfigId,
        String assessmentConfigName,
        BigDecimal transferredScore,
        BigDecimal configMaximum,
        Boolean submitted,
        OffsetDateTime transferredAt
) {}
