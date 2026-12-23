package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentDeviceCleanupPrepareResponse(
        UUID attemptId,
        UUID leaseId,
        String cleanupNonce,
        OffsetDateTime expiresAt
) {}
