package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformOrganizationCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformOrganizationDetailResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformOrganizationManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/organizations")
@RequiredArgsConstructor
public class PlatformOrganizationManagerController {

    private final PlatformOrganizationManagerService managerService;

    @GetMapping
    @PreAuthorize("hasAuthority('ORGANIZATION_VIEW')")
    public ResponseEntity<List<PlatformOrganizationDetailResponse>> getAll() {
        return ResponseEntity.ok(managerService.getOrganizations());
    }

    @GetMapping("/{organizationId}")
    @PreAuthorize("hasAuthority('ORGANIZATION_VIEW')")
    public ResponseEntity<PlatformOrganizationDetailResponse> getById(@PathVariable UUID organizationId) {
        return ResponseEntity.ok(managerService.getOrganization(organizationId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ORGANIZATION_MANAGE')")
    public ResponseEntity<PlatformOrganizationDetailResponse> create(@RequestBody @Valid PlatformOrganizationCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(managerService.createOrganization(request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('ORGANIZATION_MANAGE')")
    public ResponseEntity<Void> activate(@PathVariable UUID id) {
        managerService.updateStatus(id, "ACTIVE");
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/suspend")
    @PreAuthorize("hasAuthority('ORGANIZATION_SUSPEND')")
    public ResponseEntity<Void> suspend(@PathVariable UUID id) {
        managerService.updateStatus(id, "SUSPENDED");
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/{segment}")
    @PreAuthorize("hasAuthority('ORGANIZATION_VIEW')")
    public ResponseEntity<List<?>> getMetadataSegment(@PathVariable UUID id, @PathVariable String segment) {
        if (List.of("users", "branches", "audit-logs").contains(segment)) {
            return ResponseEntity.ok(managerService.getNestedTenantInfo(id, segment));
        } else if (List.of("payments", "subscription").contains(segment)) {
            return ResponseEntity.ok(managerService.getNestedPlatformInfo(id, segment));
        }
        return ResponseEntity.notFound().build();
    }
}
