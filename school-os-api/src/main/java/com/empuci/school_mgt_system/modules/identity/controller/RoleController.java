package com.empuci.school_mgt_system.modules.identity.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.identity.dto.request.RoleUpsertRequest;
import com.empuci.school_mgt_system.modules.identity.dto.response.PermissionResponse;
import com.empuci.school_mgt_system.modules.identity.dto.response.RoleResponse;
import com.empuci.school_mgt_system.modules.identity.service.RoleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/roles")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "roles_permissions", displayName = "roles permissions")
public class RoleController {
    private final RoleService roleService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ROLE_VIEW')")
    public ResponseEntity<List<RoleResponse>> list() { return ResponseEntity.ok(roleService.listRoles()); }

    @GetMapping("/{roleId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ROLE_VIEW')")
    public ResponseEntity<RoleResponse> get(@PathVariable UUID roleId) {
        return ResponseEntity.ok(roleService.get(roleId));
    }

    @GetMapping("/permissions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PERMISSION_VIEW')")
    public ResponseEntity<List<PermissionResponse>> permissions() { return ResponseEntity.ok(roleService.listPermissions()); }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ROLE_CREATE')")
    public ResponseEntity<RoleResponse> create(@Valid @RequestBody RoleUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roleService.create(request));
    }

    @PatchMapping("/{roleId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ROLE_UPDATE') "
         + "&& (!@roleService.isSystemRole(#roleId) "
         + "|| @authorizationEvaluator.hasOrganizationPermission(authentication, 'ROLE_UPDATE'))")
    public ResponseEntity<RoleResponse> update(@PathVariable UUID roleId, @Valid @RequestBody RoleUpsertRequest request) {
        return ResponseEntity.ok(roleService.update(roleId, request));
    }

    @DeleteMapping("/{roleId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ROLE_DELETE')")
    public ResponseEntity<Void> delete(@PathVariable UUID roleId) {
        roleService.archive(roleId);
        return ResponseEntity.noContent().build();
    }
}
