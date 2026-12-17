package com.empuci.school_mgt_system.common.notification.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.common.notification.AnnouncementBroadcastService;
import com.empuci.school_mgt_system.common.notification.TenantNotificationSettingsService;
import com.empuci.school_mgt_system.common.notification.dto.*;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast.BroadcastStatus;
import com.empuci.school_mgt_system.common.notification.model.OrganizationNotificationSetting;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Announcement broadcasting.
 *
 * <pre>
 * POST   /notifications/broadcast                  action=SAVE_DRAFT -> DRAFT   |  action=SEND_NOW -> PENDING
 * PUT    /notifications/broadcasts/{id}            edit a DRAFT (action=SEND_NOW also queues it)
 * POST   /notifications/broadcasts/{id}/send       DRAFT -> PENDING (worker sends it)
 * POST   /notifications/broadcasts/{id}/retry      FAILED / PARTIALLY_FAILED -> PENDING
 * DELETE /notifications/broadcasts/{id}            delete a DRAFT
 * GET    /notifications/broadcasts[?status=DRAFT]  list
 * GET    /notifications/broadcasts/{id}            one
 * GET    /notifications/broadcasts/{id}/deliveries per-recipient report
 * </pre>
 */
@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "in_app_notifications", displayName = "in app notifications")
public class NotificationController {

    private final AnnouncementBroadcastService broadcastService;
    private final SecurityContextHelper securityHelper;
    private final TenantNotificationSettingsService settingsService;

    /** Returns the new announcement's id (201 for a draft, 202 when queued for sending). */
    @PostMapping("/broadcast")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_PUBLISH')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "announcements", displayName = "announcements")
    public ResponseEntity<UUID> broadcastSystemAlert(
            @Valid @RequestBody GlobalDispatchRequest request
    ) {
        AnnouncementBroadcastResponse saved = broadcastService.create(
                TenantContext.getOrganizationId(),
                securityHelper.getAuthenticatedUserId(),
                BranchContext.getBranchId(),
                request
        );

        HttpStatus status = request.action() == AnnouncementAction.SEND_NOW
                ? HttpStatus.ACCEPTED
                : HttpStatus.CREATED;

        return ResponseEntity.status(status).body(saved.id());
    }

    @PutMapping("/broadcasts/{broadcastId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_PUBLISH')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "announcements", displayName = "announcements")
    public ResponseEntity<AnnouncementBroadcastResponse> updateDraft(
            @PathVariable UUID broadcastId,
            @Valid @RequestBody GlobalDispatchRequest request
    ) {
        return ResponseEntity.ok(broadcastService.updateDraft(
                TenantContext.getOrganizationId(),
                securityHelper.getAuthenticatedUserId(),
                BranchContext.getBranchId(),
                broadcastId,
                request
        ));
    }

    @PostMapping("/broadcasts/{broadcastId}/send")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_PUBLISH')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "external_notifications", displayName = "external notifications")
    public ResponseEntity<AnnouncementBroadcastResponse> sendDraft(
            @PathVariable UUID broadcastId
    ) {
        return ResponseEntity.accepted().body(broadcastService.send(
                TenantContext.getOrganizationId(),
                securityHelper.getAuthenticatedUserId(),
                BranchContext.getBranchId(),
                broadcastId
        ));
    }

    @PostMapping("/broadcasts/{broadcastId}/retry")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_PUBLISH')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "external_notifications", displayName = "external notifications")
    public ResponseEntity<AnnouncementBroadcastResponse> retry(
            @PathVariable UUID broadcastId
    ) {
        return ResponseEntity.accepted().body(broadcastService.retry(
                TenantContext.getOrganizationId(),
                securityHelper.getAuthenticatedUserId(),
                BranchContext.getBranchId(),
                broadcastId
        ));
    }

    @DeleteMapping("/broadcasts/{broadcastId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_PUBLISH')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "announcements", displayName = "announcements")
    public ResponseEntity<Void> deleteDraft(@PathVariable UUID broadcastId) {
        broadcastService.deleteDraft(
                TenantContext.getOrganizationId(),
                BranchContext.getBranchId(),
                broadcastId
        );
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/broadcasts")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "announcements", displayName = "announcements")
    public ResponseEntity<Page<AnnouncementBroadcastResponse>> getBroadcasts(
            @RequestParam(required = false) BroadcastStatus status,
            @PageableDefault(
                    size = 20,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {
        return ResponseEntity.ok(broadcastService.getBroadcasts(
                TenantContext.getOrganizationId(),
                BranchContext.getBranchId(),
                status,
                pageable
        ));
    }

    @GetMapping("/broadcasts/{broadcastId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "announcements", displayName = "announcements")
    public ResponseEntity<AnnouncementDetailResponse> getBroadcast(
            @PathVariable UUID broadcastId
    ) {
        return ResponseEntity.ok(broadcastService.getBroadcastDetail(
                TenantContext.getOrganizationId(),
                BranchContext.getBranchId(),
                broadcastId
        ));
    }

    @GetMapping("/broadcasts/{broadcastId}/attachments/{attachmentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "file_management", displayName = "file management")
    public ResponseEntity<byte[]> downloadAttachment(
            @PathVariable UUID broadcastId,
            @PathVariable UUID attachmentId
    ) {
        var file = broadcastService.downloadAttachment(
                TenantContext.getOrganizationId(),
                BranchContext.getBranchId(),
                broadcastId,
                attachmentId
        );
        MediaType type;
        try {
            type = MediaType.parseMediaType(file.contentType());
        } catch (Exception e) {
            type = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.fileName(), StandardCharsets.UTF_8)
                                .build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .body(file.content());
    }

    @DeleteMapping("/broadcasts/{broadcastId}/attachments/{attachmentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_PUBLISH')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "announcements", displayName = "announcements")
    public ResponseEntity<Void> deleteAttachment(
            @PathVariable UUID broadcastId,
            @PathVariable UUID attachmentId
    ) {
        broadcastService.deleteAttachment(
                TenantContext.getOrganizationId(),
                BranchContext.getBranchId(),
                broadcastId,
                attachmentId
        );
        return ResponseEntity.noContent().build();
    }

    /** Shows recipient addresses, so it needs the publish permission, not just view. */
    @GetMapping("/broadcasts/{broadcastId}/deliveries")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_PUBLISH')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "announcements", displayName = "announcements")
    public ResponseEntity<List<AnnouncementDeliveryResponse>> getDeliveries(
            @PathVariable UUID broadcastId
    ) {
        return ResponseEntity.ok(broadcastService.getDeliveries(
                TenantContext.getOrganizationId(),
                BranchContext.getBranchId(),
                broadcastId
        ));
    }

    @GetMapping("/template-variables")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_PUBLISH')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "announcements", displayName = "announcements")
    public ResponseEntity<TemplateVariableCatalogResponse> getTemplateVariables() {
        return ResponseEntity.ok(broadcastService.getTemplateVariableCatalog());
    }

    @GetMapping("/settings/{group}")
    @PreAuthorize("@authorizationEvaluator.hasSchoolOwnerRole(authentication)")
    public ResponseEntity<Map<String, String>> getSettings(@PathVariable String group) {
        return ResponseEntity.ok(settingsService.getSettingsForGroup(group));
    }

    @PostMapping("/settings")
    @PreAuthorize("@authorizationEvaluator.hasSchoolOwnerRole(authentication)")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "external_notifications", displayName = "external notifications")
    public ResponseEntity<Void> saveSettings(@Valid @RequestBody OrganizationNotificationSettingRequest request) {
        settingsService.saveSettings(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/test/email")
    @PreAuthorize("@authorizationEvaluator.hasSchoolOwnerRole(authentication)")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "external_notifications", displayName = "external notifications")
    public ResponseEntity<String> testEmailConfiguration() {
        settingsService.testSmtpConnection();
        return ResponseEntity.ok("SMTP gateway validation check completed successfully.");
    }
}
