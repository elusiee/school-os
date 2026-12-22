package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentComputerOperationalStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLeaseStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentComputerStatusResponse(
        UUID computerId,
        String code,
        String displayName,
        String seatLabel,
        UUID venueId,
        String venueName,
        AssessmentComputerOperationalStatus operationalStatus,
        String liveStatus,
        UUID leaseId,
        UUID sessionId,
        String assessmentName,
        UUID candidateId,
        String candidateName,
        String admissionNumber,
        AssessmentDeviceLeaseStatus leaseStatus,
        AssessmentAttemptStatus attemptStatus,
        OffsetDateTime lastHeartbeatAt,
        boolean available
) {
}
