package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record GateDismissalRestrictionPreviewResponse(
        UUID studentProfileId,
        String studentName,
        boolean matches,
        Instant evaluatedAt,
        String explanation) {}
