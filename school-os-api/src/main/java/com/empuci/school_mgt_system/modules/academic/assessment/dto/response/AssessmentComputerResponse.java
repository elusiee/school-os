package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentComputerOperationalStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentComputerResponse(
        UUID id,
        UUID venueId,
        String venueName,
        String code,
        String displayName,
        String seatLabel,
        AssessmentComputerOperationalStatus operationalStatus,
        String liveStatus,
        boolean enrolled,
        OffsetDateTime lastHeartbeatAt
) {
}
