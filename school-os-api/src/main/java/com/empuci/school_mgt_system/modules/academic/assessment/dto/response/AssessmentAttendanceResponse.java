package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttendanceStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentAttendanceResponse(
        UUID id,
        UUID candidateId,
        AssessmentAttendanceStatus status,
        OffsetDateTime occurredAt,
        UUID recordedBy,
        String explanation
) {
}
