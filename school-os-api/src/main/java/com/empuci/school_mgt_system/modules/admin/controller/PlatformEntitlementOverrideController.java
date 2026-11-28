package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.EntitlementOverrideRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.EntitlementOverrideResponse;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.PlatformEntitlementOverrideService;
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
@RequestMapping("/entitlement-overrides")
@RequiredArgsConstructor
public class PlatformEntitlementOverrideController {

    private final PlatformEntitlementOverrideService service;

    @GetMapping
    @PreAuthorize("hasAuthority('SUBSCRIPTION_VIEW')")
    public List<EntitlementOverrideResponse> list(@RequestParam(required = false) UUID organizationId) {
        return service.list(organizationId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<EntitlementOverrideResponse> create(
            @Valid @RequestBody EntitlementOverrideRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, principal.adminId()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Void> revoke(
            @PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        service.revoke(id, principal == null ? null : principal.adminId());
        return ResponseEntity.noContent().build();
    }
}
