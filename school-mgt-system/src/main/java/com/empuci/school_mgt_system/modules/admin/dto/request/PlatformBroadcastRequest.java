package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Set;

public record PlatformBroadcastRequest(
        @NotBlank(message = "Title is required") String title,
        @NotBlank(message = "Message body content is required") String body,

        // Channels choice matrix: "IN_APP", "EMAIL", "PHONE" ("SMS" is accepted as an alias)
        @NotEmpty(message = "At least one delivery channel must be specified") Set<String> channels,

        // Admin UI scopes: "ALL_TENANTS", "ACTIVE_TENANTS_ONLY", "SCHOOL_ADMINS_ONLY", "CUSTOM_LIST".
        // Legacy aliases: "SYSTEM_WIDE", "ALL_ORGANIZATIONS", "BY_ADMIN_ROLE", "CUSTOM".
        @NotBlank(message = "Targeting scope is required") String audienceScope,

        // Optional parameter qualifiers dependent on target scope selections
        String targetAdminRoleCode,
        List<String> customEmailRecipients,
        List<String> customPhoneRecipients
) {}