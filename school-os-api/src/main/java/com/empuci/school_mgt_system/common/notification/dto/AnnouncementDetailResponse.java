package com.empuci.school_mgt_system.common.notification.dto;

import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Full announcement for the detail screen / re-opening a draft: everything in
 * the list item PLUS what is needed to rebuild the compose form.
 */
public record AnnouncementDetailResponse(
        UUID id,
        UUID branchId,
        UUID createdById,
        String title,
        String message,
        String channel,
        String dispatchStatus,
        String dispatchError,
        Instant createdAt,
        Instant dispatchedAt,
        Instant updatedAt,
        int attemptCount,
        Instant nextAttemptAt,
        long totalDeliveries,
        long sentDeliveries,
        long failedDeliveries,
        long pendingDeliveries,
        Instant scheduledFor,

        // ---- compose-form fields ----
        List<String> recipients,
        String plainTextMessage,
        String emailTemplateName,
        Map<String, Object> templateVariables,
        Map<String, Object> customVariables,
        List<AttachmentInfo> attachments
) {

    /** Attachment metadata only. Bytes: GET /notifications/broadcasts/{id}/attachments/{attachmentId}. */
    public record AttachmentInfo(UUID id, String fileName, String contentType, long sizeBytes) {}

    public static AnnouncementDetailResponse from(
            AnnouncementBroadcastResponse base,
            AnnouncementBroadcast b,
            List<AttachmentInfo> attachments
    ) {
        Object html = b.getTemplateVariables() == null
                ? null
                : b.getTemplateVariables().get("customHtmlContent");

        // When the body came from customHtmlContent there was no plain text message.
        String plainText = (html instanceof String s && s.equals(b.getMessage()))
                ? null
                : b.getMessage();

        return new AnnouncementDetailResponse(
                base.id(), base.branchId(), base.createdById(), base.title(), base.message(),
                base.channel(), base.dispatchStatus(), base.dispatchError(), base.createdAt(),
                base.dispatchedAt(), base.updatedAt(), base.attemptCount(), base.nextAttemptAt(),
                base.totalDeliveries(), base.sentDeliveries(), base.failedDeliveries(),
                base.pendingDeliveries(),
                base.scheduledFor(),
                b.getRecipientTokens(),
                plainText,
                b.getEmailTemplateName(),
                b.getTemplateVariables(),
                b.getCustomVariables(),
                attachments
        );
    }
}
