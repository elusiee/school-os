package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentSessionChangeHistoryResponse(
        UUID id,
        String previousStatus,
        String newStatus,
        LocalDate previousDate,
        LocalTime previousStartTime,
        LocalTime previousEndTime,
        LocalDate newDate,
        LocalTime newStartTime,
        LocalTime newEndTime,
        String reason,
        UUID changedBy,
        OffsetDateTime createdAt) {
}
