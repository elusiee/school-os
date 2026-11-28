package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSubscriptionCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionResponse;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSubscriptionManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/subscriptions")
@RequiredArgsConstructor
public class PlatformSubscriptionManagerController {

    private final PlatformSubscriptionManagerService subscriptionService;

    @GetMapping
    @PreAuthorize("hasAuthority('SUBSCRIPTION_VIEW')")
    public ResponseEntity<List<PlatformSubscriptionResponse>> getAllSubscriptions(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) UUID planId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(subscriptionService.getAllSubscriptions(organizationId, planId, status));
    }

    @GetMapping("/{subscriptionId}")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_VIEW')")
    public ResponseEntity<PlatformSubscriptionResponse> getById(@PathVariable UUID subscriptionId) {
        return ResponseEntity.ok(subscriptionService.getSubscriptionById(subscriptionId));
    }

    /** 200 with an empty body when the organisation has no subscription. */
    @GetMapping("/organization/{organizationId}")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_VIEW')")
    public ResponseEntity<PlatformSubscriptionResponse> getByOrganizationId(@PathVariable UUID organizationId) {
        return ResponseEntity.ok(subscriptionService.getSubscriptionByOrganizationId(organizationId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<PlatformSubscriptionResponse> provisionSubscription(
            @RequestBody @Valid PlatformSubscriptionCreateRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.createSubscription(request, adminId(principal)));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Void> activateSubscription(
            @PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        subscriptionService.updateSubscriptionStatus(id, "ACTIVE", adminId(principal));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Void> cancelSubscription(
            @PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        subscriptionService.updateSubscriptionStatus(id, "CANCELLED", adminId(principal));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/suspend")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Void> suspendSubscription(
            @PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        subscriptionService.updateSubscriptionStatus(id, "SUSPENDED", adminId(principal));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/resume")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Void> resumeSubscription(
            @PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        subscriptionService.updateSubscriptionStatus(id, "ACTIVE", adminId(principal));
        return ResponseEntity.noContent().build();
    }

    private static UUID adminId(AdminAuthenticatedUser principal) {
        return principal == null ? null : principal.adminId();
    }
}
