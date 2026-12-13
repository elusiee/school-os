package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.util.List;
import java.util.UUID;

public record AuthorizationResponse(
        UUID userId,
        UUID organizationId,
        List<AuthorizationAssignment> assignments,
        List<AppointmentAccess> appointmentAccess
) {
    public AuthorizationResponse(UUID userId, UUID organizationId, List<AuthorizationAssignment> assignments) {
        this(userId, organizationId, assignments, List.of());
    }
}
