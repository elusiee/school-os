package com.empuci.school_mgt_system.modules.communication.dto;
import jakarta.validation.constraints.NotBlank;

import java.util.Map;
import java.util.UUID;
public record MessageRequest(
        UUID recipientId,
        String audienceRole,
        @NotBlank String subject,
        @NotBlank String body,
        Map<String, Object> customVariables
) {}
