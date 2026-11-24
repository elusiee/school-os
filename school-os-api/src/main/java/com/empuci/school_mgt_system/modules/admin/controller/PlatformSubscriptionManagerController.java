package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSubscriptionCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSubscriptionManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
    public ResponseEntity<List<PlatformSubscriptionResponse>> getAllSubscriptions() {
        return ResponseEntity.ok(subscriptionService.getAllSubscriptions());
    }

    @GetMapping("/{subscriptionId}")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_VIEW')")
    public ResponseEntity<PlatformSubscriptionResponse> getById(@PathVariable UUID subscriptionId) {
        return ResponseEntity.ok(subscriptionService.getSubscriptionById(subscriptionId));
    }

    @GetMapping("/organization/{organizationId}")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_VIEW')")
    public ResponseEntity<PlatformSubscriptionResponse> getByOrganizationId(@PathVariable UUID organizationId) {
        return ResponseEntity.ok(subscriptionService.getSubscriptionByOrganizationId(organizationId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<PlatformSubscriptionResponse> provisionSubscription(
            @RequestBody @Valid PlatformSubscriptionCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(subscriptionService.createSubscription(request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Void> activateSubscription(@PathVariable UUID id) {
        subscriptionService.updateSubscriptionStatus(id, "ACTIVE");
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Void> cancelSubscription(@PathVariable UUID id) {
        subscriptionService.updateSubscriptionStatus(id, "CANCELLED");
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/suspend")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Void> suspendSubscription(@PathVariable UUID id) {
        subscriptionService.updateSubscriptionStatus(id, "SUSPENDED");
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/resume")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Void> resumeSubscription(@PathVariable UUID id) {
        subscriptionService.updateSubscriptionStatus(id, "ACTIVE");
        return ResponseEntity.noContent().build();
    }
}
