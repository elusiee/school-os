package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentDeviceHeartbeatResponse(
        UUID computerId,
        String computerCode,
        String displayName,
        String status,
        UUID leaseId,
        OffsetDateTime serverTime
) {
}
