package com.empuci.school_mgt_system.modules.organization.dto.response;

import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.entity.SubscriptionTier;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Public response projection for an organization.
 * The branches/classes collections are intentionally omitted; they were already
 * hidden from the previous entity JSON and remain internal.
 */
public record OrganizationResponse(
        UUID id,
        String name,
        String address,
        String phone,
        String email,
        String slug,
        Boolean hasBranches,
        UUID defaultBranchId,
        SubscriptionTier subscriptionTier,
        Map<String, Object> brandingConfig,
        Instant createdAt,
        Instant updatedAt
) {
    public static OrganizationResponse from(Organization organization) {
        return new OrganizationResponse(
                organization.getId(),
                organization.getName(),
                organization.getAddress(),
                organization.getPhone(),
                organization.getEmail(),
                organization.getSlug(),
                organization.getHasBranches(),
                organization.getDefaultBranchId(),
                organization.getSubscriptionTier(),
                organization.getBrandingConfig(),
                organization.getCreatedAt(),
                organization.getUpdatedAt()
        );
    }
}
