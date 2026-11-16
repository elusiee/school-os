package com.empuci.school_mgt_system.modules.communication.dto;
import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record AnnouncementRequest(
        @NotBlank String title,
        @NotBlank String body,
        String audienceRole,
        Map<String, Object> customVariables
) {}
