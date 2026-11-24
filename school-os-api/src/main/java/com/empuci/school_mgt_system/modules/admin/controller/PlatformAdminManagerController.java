package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformAdminCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformRoleUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformAdminSummaryResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPermissionResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformRoleResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAdminManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class PlatformAdminManagerController {

    private final PlatformAdminManagerService adminManagerService;

    // --- Admin Endpoints ---
    @GetMapping("/admins")
    @PreAuthorize("hasAuthority('ADMIN_VIEW')")
    public ResponseEntity<List<PlatformAdminSummaryResponse>> getAllAdmins() {
        return ResponseEntity.ok(adminManagerService.getAllAdmins());
    }

    @PostMapping("/admins")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE')")
    public ResponseEntity<PlatformAdminSummaryResponse> createAdmin(@RequestBody @Valid PlatformAdminCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminManagerService.createAdmin(request));
    }

    @PostMapping("/admins/{id}/activate")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE')")
    public ResponseEntity<Void> activateAdmin(@PathVariable UUID id) {
        adminManagerService.updateAdminStatus(id, "ACTIVE");
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/admins/{id}/suspend")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE')")
    public ResponseEntity<Void> suspendAdmin(@PathVariable UUID id) {
        adminManagerService.updateAdminStatus(id, "SUSPENDED");
        return ResponseEntity.noContent().build();
    }

    // --- Role & Permission Endpoints ---
    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('ADMIN_VIEW')")
    public ResponseEntity<List<PlatformRoleResponse>> getAllRoles() {
        return ResponseEntity.ok(adminManagerService.getAllRoles());
    }

    @PostMapping("/roles")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE')")
    public ResponseEntity<PlatformRoleResponse> createRole(@RequestBody @Valid PlatformRoleUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminManagerService.createPlatformRole(request));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('ADMIN_VIEW')")
    public ResponseEntity<List<PlatformPermissionResponse>> getAllPermissions() {
        return ResponseEntity.ok(adminManagerService.getAllPermissions());
    }

    // --- Fine-Grained Role-Permission Assignment Operations ---

    /**
     * Updates the full permission configuration array assigned to an internal platform role.
     */
    @PutMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasAuthority('ADMIN_MANAGE')")
    public ResponseEntity<String> updateRolePermissions(
            @PathVariable UUID roleId,
            @RequestBody @Valid com.empuci.school_mgt_system.modules.admin.dto.request.PlatformRolePermissionsUpdateRequest request) {
        adminManagerService.updateRolePermissions(roleId, request);
        return ResponseEntity.ok("Platform role permissions synchronized and updated successfully.");
    }

    /**
     * Lists the explicit permissions currently linked to a target platform role.
     * Concern separated: No raw entity manager or query strings exist here.
     */
    @GetMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasAuthority('ADMIN_VIEW')")
    public ResponseEntity<List<PlatformPermissionResponse>> getRolePermissions(@PathVariable UUID roleId) {
        List<PlatformPermissionResponse> permissions =
                adminManagerService.getPermissionsByRoleId(roleId);
        return ResponseEntity.ok(permissions);
    }
}
