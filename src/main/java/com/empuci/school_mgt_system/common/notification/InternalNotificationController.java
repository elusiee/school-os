package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.dto.PagedNotificationsResponse;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class InternalNotificationController {

    private final InternalNotificationRepository repository;
    private final SecurityContextHelper securityContextHelper;
    private final com.empuci.school_mgt_system.common.service.AuthorizationService authorizationService;

    // --- 1. FETCH ISOLATED UNREAD BADGE ALERTS ---
    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_VIEW')")
    public ResponseEntity<PagedNotificationsResponse> getBranchAlerts(
            @RequestParam(required = false) String role,
            @RequestParam(required = false, defaultValue = "false") Boolean isRead,
            @RequestParam(required = false, defaultValue = "0") @Min(0) int page,
            @RequestParam(required = false, defaultValue = "20") @Min(1) @Max(100) int size) {

        // Enforce structural active branch safety fence isolation parameters
        UUID activeBranchId = BranchContext.getBranchId();
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        if (organizationId == null || userId == null || activeBranchId == null) {
            throw new IllegalStateException("Notification access requires tenant, user, and branch context");
        }
        // The person's own roles decide what they see, exactly as for mark-read, delete and clear-all.
        // An optional ?role= can only narrow that to one of their own roles; it never widens it.
        var targetRoles = visibleRoles(userId, organizationId);
        if (role != null && !role.isBlank()) {
            String requestedRole = role.toUpperCase().trim();
            targetRoles = targetRoles.contains(requestedRole) ? java.util.List.of(requestedRole) : java.util.List.<String>of();
        }
        if (targetRoles.isEmpty()) {
            return ResponseEntity.ok(new PagedNotificationsResponse(java.util.List.of(), page, size, 0L, 0));
        }

        // Sort descending by timeline log creation fields so newest events sit on top
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());

        Page<InternalNotificationEntity> alertPage = repository
                .findVisibleToUser(organizationId, activeBranchId, userId, targetRoles, isRead, pageable);

        return ResponseEntity.ok(new PagedNotificationsResponse(
                alertPage.getContent(),
                alertPage.getNumber(),
                alertPage.getSize(),
                alertPage.getTotalElements(),
                alertPage.getTotalPages()
        ));
    }

    // --- 2. MARK INDIVIDUAL NOTIFICATION AS READ ---
    @PatchMapping("/{notificationId}/read")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_VIEW')")
    public ResponseEntity<Void> clearNotificationBadge(@PathVariable UUID notificationId) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID branchId = BranchContext.getBranchId();
        if (organizationId == null || userId == null || branchId == null) {
            throw new IllegalStateException("Notification access requires tenant, user, and branch context");
        }
        var targetRoles = visibleRoles(userId, organizationId);
        InternalNotificationEntity alert = repository.findVisibleNotification(
                        notificationId, organizationId, branchId, userId, targetRoles)
                .orElseThrow(() -> new IllegalArgumentException("Notification access denied"));

        alert.setIsRead(true);
        repository.save(alert);

        return ResponseEntity.ok().build();
    }

    // --- 3. DELETE SINGLE NOTIFICATION ---
    @DeleteMapping("/{notificationId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_VIEW')")
    @Transactional
    public ResponseEntity<Void> deleteNotification(@PathVariable UUID notificationId) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID branchId = BranchContext.getBranchId();
        if (organizationId == null || userId == null || branchId == null) {
            throw new IllegalStateException("Notification access requires tenant, user, and branch context");
        }
        var targetRoles = visibleRoles(userId, organizationId);

        InternalNotificationEntity alert = repository.findVisibleNotification(
                        notificationId, organizationId, branchId, userId, targetRoles)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Notification not found"));

        repository.delete(alert);
        return ResponseEntity.noContent().build();   // 204
    }

    // --- 4. CLEAR ALL *READ* NOTIFICATIONS (bulk) ---
    @DeleteMapping("/read")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_VIEW')")
    @Transactional
    public ResponseEntity<Map<String, Integer>> clearAllReadNotifications() {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID branchId = BranchContext.getBranchId();
        if (organizationId == null || userId == null || branchId == null) {
            throw new IllegalStateException("Notification access requires tenant, user, and branch context");
        }
        var targetRoles = visibleRoles(userId, organizationId);

        int totalDeleted = 0;
        // Fetch-and-delete in batches: page 0 each time, because deleted rows shuffle out
        while (true) {
            Page<InternalNotificationEntity> batch = repository.findVisibleToUser(
                    organizationId, branchId, userId, targetRoles, true,
                    PageRequest.of(0, 200, Sort.by("createdAt").ascending()));
            if (!batch.hasContent()) break;

            repository.deleteAllInBatch(batch.getContent());
            totalDeleted += batch.getNumberOfElements();

            if (!batch.hasNext()) break;
        }
        return ResponseEntity.ok(Map.of("deleted", totalDeleted));
    }

    /**
     * The role names an alert can be addressed to for this person.
     * Alerts raised by the system are written with the target "ADMIN", but no role is called that any more
     * (the school's roles are SCHOOL_OWNER, SCHOOL_ADMINISTRATOR and so on), so those two roles stand in for it.
     */
    private java.util.List<String> visibleRoles(UUID userId, UUID organizationId) {
        java.util.Set<String> roles = new java.util.LinkedHashSet<>();
        authorizationService.getUserRoles(userId, organizationId).forEach(r -> roles.add(r.toUpperCase()));
        if (roles.contains("SCHOOL_OWNER") || roles.contains("SCHOOL_ADMINISTRATOR")) {
            roles.add("ADMIN");
        }
        return java.util.List.copyOf(roles);
    }
}
