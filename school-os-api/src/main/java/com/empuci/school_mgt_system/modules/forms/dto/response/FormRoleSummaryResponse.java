package com.empuci.school_mgt_system.modules.forms.dto.response;

import java.util.UUID;

/** Lightweight active role descriptor for form audience selection and display. */
public record FormRoleSummaryResponse(
        UUID id,
        String name,
        String description,
        boolean systemRole
) {
}
