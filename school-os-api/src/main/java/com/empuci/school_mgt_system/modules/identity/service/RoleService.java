package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.modules.identity.dto.request.RoleUpsertRequest;
import com.empuci.school_mgt_system.modules.identity.dto.response.PermissionResponse;
import com.empuci.school_mgt_system.modules.identity.dto.response.RoleResponse;
import com.empuci.school_mgt_system.modules.identity.entity.*;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
@RequiredArgsConstructor
public class RoleService {
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final OrganizationRepository organizationRepository;

    @Transactional(readOnly = true)
    public List<RoleResponse> listRoles() {
        return roleRepository.findByOrganizationId(orgId()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public RoleResponse get(UUID roleId) {
        return toResponse(owned(roleId));
    }

    @Transactional(readOnly = true)
    public List<PermissionResponse> listPermissions() {
        return permissionRepository.findAll().stream()
                .sorted(Comparator.comparing(Permission::getModule).thenComparing(Permission::getCode))
                .map(p -> new PermissionResponse(p.getId(), p.getCode(), p.getName(), p.getDescription(), p.getModule()))
                .toList();
    }

    @Transactional
    public RoleResponse create(RoleUpsertRequest request) {
        UUID organizationId = orgId();
        if (roleRepository.findByOrganizationIdAndName(organizationId, request.name().trim()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Role name already exists");
        }
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
        Role role = Role.builder().organization(organization).name(request.name().trim())
                .description(request.description()).systemRole(false).active(true).build();
        role = roleRepository.save(role);
        applyPermissions(role, request.permissionCodes());
        return toResponse(roleRepository.save(role));
    }

//    @Transactional
//    public RoleResponse update(UUID roleId, RoleUpsertRequest request) {
//        Role role = owned(roleId);
//        if (role.isSystemRole()) {
//            throw new ResponseStatusException(HttpStatus.CONFLICT, "System roles cannot be modified");
//        }
//        role.setName(request.name().trim());
//        role.setDescription(request.description());
//        if (request.permissionCodes() != null) applyPermissions(role, request.permissionCodes());
//        return toResponse(roleRepository.save(role));
//    }

    @Transactional
    public RoleResponse update(UUID roleId, RoleUpsertRequest request) {
        Role role = owned(roleId);
        if (!role.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived roles cannot be edited");
        }
        if (role.isSystemRole()) {
            if ("SCHOOL_OWNER".equals(role.getName())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "School Owner role is protected");
            }
            if ("PARENT".equals(role.getName())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Parent role is protected");
            }
            if (request.name() == null
                    || !role.getName().equals(request.name().trim())
                    || !java.util.Objects.equals(role.getDescription(), request.description())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Built-in role name and description cannot be modified");
            }
            if (request.permissionCodes() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Permission codes are required");
            }
            applyPermissions(role, request.permissionCodes());
            return toResponse(roleRepository.save(role));
        }
        role.setName(request.name().trim());
        role.setDescription(request.description());
        if (request.permissionCodes() != null) applyPermissions(role, request.permissionCodes());
        return toResponse(roleRepository.save(role));
    }

    @Transactional
    public void archive(UUID roleId) {
        Role role = owned(roleId);
        if (role.isSystemRole()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "System roles cannot be deleted");
        }
        role.setActive(false);
        roleRepository.save(role);
    }

//    private void applyPermissions(Role role, Set<String> codes) {
//        role.getRolePermissions().clear();
//        if (codes == null || codes.isEmpty()) return;
//        List<Permission> permissions = permissionRepository.findAll().stream()
//                .filter(p -> codes.contains(p.getCode())).toList();
//        if (permissions.size() != codes.size()) {
//            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "One or more permission codes are invalid");
//        }
//        for (Permission permission : permissions) {
//            role.getRolePermissions().add(RolePermission.builder()
//                    .id(new RolePermissionId(role.getId(), permission.getId()))
//                    .role(role).permission(permission).build());
//        }
//    }


    private void applyPermissions(Role role, Set<String> codes) {
        Set<String> requestedCodes = codes == null ? Set.of() : codes;

        List<Permission> permissions = permissionRepository.findAll().stream()
                .filter(permission -> requestedCodes.contains(permission.getCode()))
                .toList();

        if (permissions.size() != requestedCodes.size()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "One or more permission codes are invalid"
            );
        }

        // Remove associations that are no longer requested.
        role.getRolePermissions().removeIf(rolePermission ->
                !requestedCodes.contains(
                        rolePermission.getPermission().getCode()
                )
        );

        // Identify permissions already associated with this role.
        Set<String> existingCodes = role.getRolePermissions().stream()
                .map(rolePermission -> rolePermission.getPermission().getCode())
                .collect(java.util.stream.Collectors.toSet());

        // Add only new associations.
        for (Permission permission : permissions) {
            if (!existingCodes.contains(permission.getCode())) {
                role.getRolePermissions().add(
                        RolePermission.builder()
                                .id(new RolePermissionId(role.getId(), permission.getId()))
                                .role(role)
                                .permission(permission)
                                .build()
                );
            }
        }
    }

    @Transactional(readOnly = true)
    public boolean isSystemRole(UUID roleId) {
        return owned(roleId).isSystemRole();
    }

    private Role owned(UUID roleId) {
        return roleRepository.findById(roleId)
                .filter(r -> orgId().equals(r.getOrganization().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Role not found"));
    }

    private UUID orgId() {
        UUID id = TenantContext.getOrganizationId();
        if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Organization context missing");
        return id;
    }

    private RoleResponse toResponse(Role role) {
        Set<String> codes = role.getRolePermissions().stream()
                .map(rp -> rp.getPermission().getCode()).collect(java.util.stream.Collectors.toUnmodifiableSet());
        return new RoleResponse(role.getId(), role.getOrganization().getId(), role.getName(), role.getDescription(),
                role.isSystemRole(), role.isActive(), codes);
    }
}
