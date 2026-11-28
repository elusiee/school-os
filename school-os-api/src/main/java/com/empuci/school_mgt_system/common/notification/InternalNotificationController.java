
package com.empuci.school_mgt_system.common.notification;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.common.notification.dto.PagedNotificationsResponse;
import com.empuci.school_mgt_system.common.notification.dto.UnreadNotificationCountResponse;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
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

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "in_app_notifications", displayName = "in app notifications")
public class InternalNotificationController {

    private static final String EMPTY_TARGET = "__NO_MATCHING_TARGET__";

    private final InternalNotificationRepository repository;
    private final SecurityContextHelper securityContextHelper;
    private final AuthorizationService authorizationService;

    // 1. FETCH NOTIFICATIONS
    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_VIEW')")
    public ResponseEntity<PagedNotificationsResponse> getBranchAlerts(
            @RequestParam(required = false) String role,
            @RequestParam(required = false, defaultValue = "false") Boolean isRead,
            @RequestParam(required = false, defaultValue = "0") @Min(0) int page,
            @RequestParam(required = false, defaultValue = "20") @Min(1) @Max(100) int size) {

        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();

        UUID branchId = requireNotificationBranchContext(
                organizationId,
                userId
        );

        List<String> targetRoles = visibleRoles(
                userId,
                organizationId,
                branchId
        );

        Set<String> targetPermissions = visiblePermissions(
                userId,
                organizationId,
                branchId
        );

        // An optional role filter only narrows role-targeted notifications.
        if (role != null && !role.isBlank()) {
            String requestedRole = role.toUpperCase().trim();

            targetRoles = targetRoles.contains(requestedRole)
                    ? List.of(requestedRole)
                    : List.of();
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by("createdAt").descending()
        );

        Page<InternalNotificationEntity> alertPage =
                repository.findVisibleToUser(
                        organizationId,
                        branchId,
                        userId,
                        safeRoles(targetRoles),
                        safePermissions(targetPermissions),
                        isRead,
                        pageable
                );

        return ResponseEntity.ok(
                new PagedNotificationsResponse(
                        alertPage.getContent(),
                        alertPage.getNumber(),
                        alertPage.getSize(),
                        alertPage.getTotalElements(),
                        alertPage.getTotalPages()
                )
        );
    }

    // Lightweight count for the header bell. Uses exactly the same visibility rules as the inbox list.
    @GetMapping("/unread-count")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_VIEW')")
    public ResponseEntity<UnreadNotificationCountResponse> getUnreadCount() {

        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID branchId = requireNotificationBranchContext(organizationId, userId);

        long count = repository.countUnreadVisibleToUser(
                organizationId,
                branchId,
                userId,
                safeRoles(visibleRoles(userId, organizationId, branchId)),
                safePermissions(visiblePermissions(userId, organizationId, branchId))
        );

        return ResponseEntity.ok(new UnreadNotificationCountResponse(count));
    }

    // 2. MARK INDIVIDUAL NOTIFICATION AS READ
    @PatchMapping("/{notificationId}/read")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_VIEW')")
    public ResponseEntity<Void> clearNotificationBadge(
            @PathVariable UUID notificationId) {

        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();

        UUID branchId = requireNotificationBranchContext(
                organizationId,
                userId
        );

        InternalNotificationEntity alert =
                findVisibleNotification(
                        notificationId,
                        organizationId,
                        branchId,
                        userId
                );

        alert.setIsRead(true);
        repository.save(alert);

        return ResponseEntity.noContent().build();
    }

    // 3. DELETE SINGLE NOTIFICATION
    @DeleteMapping("/{notificationId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_VIEW')")
    @Transactional
    public ResponseEntity<Void> deleteNotification(
            @PathVariable UUID notificationId) {

        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();

        UUID branchId = requireNotificationBranchContext(
                organizationId,
                userId
        );

        InternalNotificationEntity alert =
                findVisibleNotification(
                        notificationId,
                        organizationId,
                        branchId,
                        userId
                );

        repository.delete(alert);

        return ResponseEntity.noContent().build();
    }

    // 4. DELETE ALL READ NOTIFICATIONS VISIBLE TO THIS USER
    @DeleteMapping("/read")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_VIEW')")
    @Transactional
    public ResponseEntity<Map<String, Integer>> clearAllReadNotifications() {

        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();

        UUID branchId = requireNotificationBranchContext(
                organizationId,
                userId
        );

        List<String> targetRoles = visibleRoles(
                userId,
                organizationId,
                branchId
        );

        Set<String> targetPermissions = visiblePermissions(
                userId,
                organizationId,
                branchId
        );

        int totalDeleted = 0;

        while (true) {
            Page<InternalNotificationEntity> batch =
                    repository.findVisibleToUser(
                            organizationId,
                            branchId,
                            userId,
                            safeRoles(targetRoles),
                            safePermissions(targetPermissions),
                            true,
                            PageRequest.of(
                                    0,
                                    200,
                                    Sort.by("createdAt").ascending()
                            )
                    );

            if (!batch.hasContent()) {
                break;
            }

            int batchSize = batch.getNumberOfElements();

            repository.deleteAllInBatch(batch.getContent());

            totalDeleted += batchSize;

            if (batchSize < 200) {
                break;
            }
        }

        return ResponseEntity.ok(
                Map.of("deleted", totalDeleted)
        );
    }

    // Resolve a notification only if it is visible to the authenticated user.
    private InternalNotificationEntity findVisibleNotification(
            UUID notificationId,
            UUID organizationId,
            UUID branchId,
            UUID userId) {

        List<String> targetRoles = visibleRoles(
                userId,
                organizationId,
                branchId
        );

        Set<String> targetPermissions = visiblePermissions(
                userId,
                organizationId,
                branchId
        );

        return repository.findVisibleNotification(
                        notificationId,
                        organizationId,
                        branchId,
                        userId,
                        safeRoles(targetRoles),
                        safePermissions(targetPermissions)
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Notification not found"
                ));
    }

    // Determine which role-targeted notifications are visible to this user.
    private List<String> visibleRoles(
            UUID userId,
            UUID organizationId,
            UUID branchId) {

        Set<String> roles = new LinkedHashSet<>();

        authorizationService
                .getUserRoles(userId, organizationId, branchId)
                .forEach(role -> roles.add(role.toUpperCase()));

        // Retained for compatibility with existing ADMIN-targeted notifications.
        if (roles.contains("SCHOOL_OWNER")
                || roles.contains("SCHOOL_ADMINISTRATOR")) {
            roles.add("ADMIN");
        }

        return List.copyOf(roles);
    }

    // Determine which permission-targeted notifications are visible to this user.
    private Set<String> visiblePermissions(
            UUID userId,
            UUID organizationId,
            UUID branchId) {

        return new LinkedHashSet<>(
                authorizationService.getUserPermissions(
                        userId,
                        organizationId,
                        branchId
                )
        );
    }

    // Avoid passing empty collections to JPQL IN clauses.
    private List<String> safeRoles(List<String> roles) {
        return roles.isEmpty()
                ? List.of(EMPTY_TARGET)
                : roles;
    }

    private Set<String> safePermissions(Set<String> permissions) {
        return permissions.isEmpty()
                ? Set.of(EMPTY_TARGET)
                : permissions;
    }

    // Organization-level users may operate without an active branch.
    // Branch-level users must have an active branch.
    private UUID requireNotificationBranchContext(
            UUID organizationId,
            UUID userId) {

        if (organizationId == null || userId == null) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Notification access requires tenant and user context"
            );
        }

        UUID branchId = BranchContext.getBranchId();

        if (branchId == null) {

            boolean hasOrganizationPermission =
                    authorizationService.hasOrganizationPermission(
                            userId,
                            organizationId,
                            null,
                            "NOTIFICATION_VIEW"
                    );

            if (!hasOrganizationPermission) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "An active branch is required for notification access"
                );
            }
        }

        return branchId;
    }
}
