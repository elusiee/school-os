package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Set;

public record PlatformBroadcastRequest(
        @NotBlank(message = "Title is required") String title,
        @NotBlank(message = "Message body content is required") String body,

        // Channels choice matrix: "IN_APP", "EMAIL", "PHONE"
        @NotEmpty(message = "At least one delivery channel must be specified") Set<String> channels,

        // Audience Targeting Scope: "SYSTEM_WIDE", "ALL_ORGANIZATIONS", "BY_ADMIN_ROLE", "CUSTOM"
        @NotBlank(message = "Targeting scope is required") String audienceScope,

        // Optional parameter qualifiers dependent on target scope selections
        String targetAdminRoleCode,
        List<String> customEmailRecipients,
        List<String> customPhoneRecipients
) {}