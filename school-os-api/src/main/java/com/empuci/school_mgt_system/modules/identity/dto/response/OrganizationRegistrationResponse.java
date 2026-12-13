package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.util.UUID;

public record OrganizationRegistrationResponse(
        UUID organizationId,
        String organizationName,
        String schoolSlug,
        UUID ownerUserId,
        String ownerEmail,
        UUID ownerRoleId,
        UUID selectedPlanId
) {
}