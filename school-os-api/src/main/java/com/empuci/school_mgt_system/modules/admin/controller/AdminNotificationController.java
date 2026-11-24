package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.AdminUnreadCountResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PagedAdminNotificationsResponse;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.AdminNotificationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/notifications")
@Validated
@RequiredArgsConstructor
public class AdminNotificationController {

    private final AdminNotificationService service;

    @GetMapping
    public ResponseEntity<PagedAdminNotificationsResponse> list(
            @AuthenticationPrincipal AdminAuthenticatedUser principal,
            @RequestParam(required = false, defaultValue = "false") boolean isRead,
            @RequestParam(required = false, defaultValue = "0") @Min(0) int page,
            @RequestParam(required = false, defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return ResponseEntity.ok(service.list(requireAdminId(principal), isRead, page, size));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<AdminUnreadCountResponse> unreadCount(
            @AuthenticationPrincipal AdminAuthenticatedUser principal
    ) {
        return ResponseEntity.ok(new AdminUnreadCountResponse(service.countUnread(requireAdminId(principal))));
    }

    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<Void> markRead(
            @PathVariable UUID notificationId,
            @AuthenticationPrincipal AdminAuthenticatedUser principal
    ) {
        service.markRead(requireAdminId(principal), notificationId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/read")
    public ResponseEntity<Map<String, Integer>> markAllRead(
            @AuthenticationPrincipal AdminAuthenticatedUser principal
    ) {
        int updated = service.markAllRead(requireAdminId(principal));
        return ResponseEntity.ok(Map.of("updated", updated));
    }

    private UUID requireAdminId(AdminAuthenticatedUser principal) {
        if (principal == null || principal.adminId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Admin authentication required");
        }
        return principal.adminId();
    }
}
