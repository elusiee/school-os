package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermissionId;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RoleProvisioningService {

    /** Canonical post-V58 PARENT permissions (13). */
    public static final Set<String> PARENT_CANONICAL_PERMISSIONS = Set.of(
            "RESULT_VIEW", "RESULT_PRINT", "ATTENDANCE_VIEW",
            "FEE_VIEW", "PAYMENT_VIEW",
            "RECEIPT_VIEW", "RECEIPT_PRINT",
            "ANNOUNCEMENT_VIEW", "MESSAGE_VIEW", "MESSAGE_SEND", "NOTIFICATION_VIEW",
            "PARENT_PORTAL_VIEW", "ACADEMIC_SESSION_VIEW"
    );

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;

    /**
     * Idempotently ensures the system PARENT role exists for the organization with canonical permissions.
     * Does NOT modify an existing PARENT role (create-if-missing only).
     */
    @Transactional
    public Role ensureParentRole(Organization organization) {
        Optional<Role> existing = roleRepository.findByOrganizationIdAndName(organization.getId(), "PARENT");
        if (existing.isPresent()) {
            return existing.get();
        }
        Role parentRole = Role.builder()
                .organization(organization)
                .name("PARENT")
                .description("Access to the parent's linked children and related information")
                .systemRole(true)
                .active(true)
                .build();
        parentRole = roleRepository.save(parentRole);
        final Role savedParentRole = parentRole;
        List<Permission> perms = permissionRepository.findAll().stream()
                .filter(p -> PARENT_CANONICAL_PERMISSIONS.contains(p.getCode()))
                .toList();
        Set<RolePermission> links = new HashSet<>();
        for (Permission p : perms) {
            links.add(RolePermission.builder()
                    .id(new RolePermissionId(savedParentRole.getId(), p.getId()))
                    .role(savedParentRole)
                    .permission(p)
                    .build());
        }
        savedParentRole.getRolePermissions().addAll(links);
        return roleRepository.save(savedParentRole);
    }

    /**
     * Creates the SCHOOL_OWNER system role for a new organization with all permissions except PARENT_PORTAL_VIEW.
     * This is used during registration (owner role creation). Not idempotent across repeated calls for same org
     * in the current flow; caller is responsible for ensuring this runs once per new org setup as today.
     */
    @Transactional
    public Role createSchoolOwnerRole(Organization organization) {
        Role ownerRole = Role.builder()
                .organization(organization)
                .name("SCHOOL_OWNER")
                .description("Full control over this school and its users")
                .systemRole(true)
                .active(true)
                .build();
        ownerRole = roleRepository.save(ownerRole);
        final Role persistedOwnerRole = ownerRole;
        List<Permission> permissions = permissionRepository.findAll().stream()
                .filter(p -> !"PARENT_PORTAL_VIEW".equals(p.getCode()))
                .toList();
        Set<RolePermission> links = new HashSet<>();
        for (Permission permission : permissions) {
            links.add(RolePermission.builder()
                    .id(new RolePermissionId(persistedOwnerRole.getId(), permission.getId()))
                    .role(persistedOwnerRole)
                    .permission(permission)
                    .build());
        }
        persistedOwnerRole.getRolePermissions().addAll(links);
        return roleRepository.save(persistedOwnerRole);
    }
}
