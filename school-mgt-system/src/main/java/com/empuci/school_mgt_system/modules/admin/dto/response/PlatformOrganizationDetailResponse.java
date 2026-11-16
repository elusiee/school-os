package com.empuci.school_mgt_system.modules.admin.dto.response;

import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import lombok.*;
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
}
