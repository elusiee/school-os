package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentDeviceHeartbeatResponse(
        UUID computerId,
        String computerCode,
        String displayName,
        String status,
        UUID leaseId,
        OffsetDateTime serverTime,
        String leaseStatus,
        UUID sessionId,
        UUID candidateId,
        Boolean practiceMode,
        UUID attemptId,
        String attemptStatus,
        boolean recoveryRequired,
        String recoveryMessage
) {
    public AssessmentDeviceHeartbeatResponse(
            UUID computerId,
            String computerCode,
            String displayName,
            String status,
            UUID leaseId,
            OffsetDateTime serverTime
    ) {
        this(computerId, computerCode, displayName, status, leaseId, serverTime,
                null, null, null, null, null, null, false, null);
    }
}
