package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.util.UUID;

public record EligibleDismissalClassResponse(
        UUID classId,
        String className
) {
}
