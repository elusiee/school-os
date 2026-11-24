package com.empuci.school_mgt_system.modules.admin.dto.response;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlatformOrganizationDetailResponse {
    private UUID id;
    private String name;
    private String slug;
    private String email;
    private String address;
    private String phone;
    private String subscriptionStatus;
    private String activePlanName;

    /** ACTIVE or PENDING_DELETION. A deleted school is not returned at all. */
    private String lifecycleStatus;
    private Instant deletionRequestedAt;
    private Instant deletionScheduledFor;
    private String deletionReason;
}
