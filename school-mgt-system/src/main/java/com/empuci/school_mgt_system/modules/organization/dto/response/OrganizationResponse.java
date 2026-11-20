package com.empuci.school_mgt_system.modules.organization.dto.response;

import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import com.empuci.school_mgt_system.modules.organization.entity.SubscriptionTier;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Public response projection for an organization.
 * The branches/classes collections are intentionally omitted; they were already
 * hidden from the previous entity JSON and remain internal.
 *
 * <p>The deletion fields are always present so a client can tell, without a second call,
 * whether the school is scheduled for removal and when. They are {@code null}/ACTIVE for a
 * school that is not going anywhere.</p>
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
        OrganizationLifecycleStatus lifecycleStatus,
        Instant deletionRequestedAt,
        Instant deletionScheduledFor,
        String deletionReason,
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
                organization.getLifecycleStatus() == null
                        ? OrganizationLifecycleStatus.ACTIVE
                        : organization.getLifecycleStatus(),
                organization.getDeletionRequestedAt(),
                organization.getDeletionScheduledFor(),
                organization.getDeletionReason(),
                organization.getCreatedAt(),
                organization.getUpdatedAt()
        );
    }
}
