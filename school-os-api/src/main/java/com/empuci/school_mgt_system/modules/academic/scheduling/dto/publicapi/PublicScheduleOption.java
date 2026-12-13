package com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi;

import java.util.UUID;

public record PublicScheduleOption(
        UUID sessionId,
        String sessionName,
        UUID termId,
        String termName
) {
}
