package com.empuci.school_mgt_system.modules.communication.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record AnnouncementRequest(
        @NotBlank @Size(max = 255) String title,
        @NotBlank @Size(max = 100_000) String body,
        @Size(max = 50) @Pattern(regexp = "^[A-Za-z0-9_ -]*$", message = "audienceRole may only contain letters, numbers, spaces, hyphens and underscores") String audienceRole,
        Map<String, Object> customVariables
) {}
