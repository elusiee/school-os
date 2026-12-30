package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record StudentDismissalHistoryResponse(
        UUID id,
        String source,
        String action,
        UUID actorUserId,
        String reason,
        Map<String, Object> beforeState,
        Map<String, Object> afterState,
        Instant recordedAt
) {
}
