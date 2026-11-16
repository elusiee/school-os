package com.empuci.school_mgt_system.common.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record GlobalDispatchRequest(
        @NotEmpty(message = "Recipient handles list cannot be empty") List<String> recipients,
        @NotNull(message = "Target message delivery channel is required") MessageChannel channel,
        @NotBlank(message = "Message header title or email subject is required") String title,
        String plainTextMessage, // Fallback body text used for raw SMS and WhatsApp text lines
        String emailTemplateName, // e.g., "payment-receipt" (Pass null if channel is SMS/WhatsApp)
        Map<String, Object> templateVariables, // Injected values map for Thymeleaf templates
        Map<String, Object> customVariables,

        // SAVE_DRAFT = store only, SEND_NOW = store and queue for the worker.
        @NotNull(message = "action is required: SAVE_DRAFT or SEND_NOW") AnnouncementAction action,
        List<AttachmentPayload> attachments,

        Instant scheduledFor
) {}
