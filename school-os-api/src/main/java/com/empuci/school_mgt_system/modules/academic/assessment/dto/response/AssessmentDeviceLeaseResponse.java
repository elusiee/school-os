package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLeaseStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentDeviceLeaseResponse(
        UUID id,
        UUID computerId,
        String computerCode,
        UUID sessionId,
        UUID candidateId,
        String candidateName,
        String admissionNumber,
        AssessmentDeviceLeaseStatus status,
        OffsetDateTime assignedAt
) {
}
