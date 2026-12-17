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

    /** Approved ordinary Teacher baseline. Resource scopes still limit classroom data. */
    public static final Set<String> TEACHER_CANONICAL_PERMISSIONS = Set.of(
            "DASHBOARD_VIEW",
            "ACADEMIC_SESSION_VIEW",
            "TERM_VIEW",
            "CLASS_VIEW",
            "CLASS_SECTION_VIEW",
            "SUBJECT_VIEW",
            "STUDENT_VIEW",
            "ATTENDANCE_VIEW",
            "ATTENDANCE_MARK",
            "ATTENDANCE_UPDATE",
            "ASSESSMENT_VIEW",
            "ASSESSMENT_SCHEDULE_VIEW",
            "SCORE_VIEW",
            "SCORE_CREATE",
            "SCORE_UPDATE",
            "SCORE_SUBMIT",
            "ASSIGNMENT_VIEW",
            "ASSIGNMENT_CREATE",
            "ASSIGNMENT_UPDATE",
            "ASSIGNMENT_PUBLISH",
            "ASSIGNMENT_TRACK",
            "ASSIGNMENT_SCORE",
            "TIMETABLE_VIEW",
            "ANNOUNCEMENT_VIEW",
            "MESSAGE_VIEW",
            "MESSAGE_SEND",
            "NOTIFICATION_VIEW",
            "RESULT_VIEW",
            "ASSET_UPLOAD",
            "ASSET_VIEW"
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
     * Idempotently ensures the canonical system TEACHER role exists for a new organization.
     * Existing roles are left untouched; the corrective migration normalizes existing tenants.
     */
    @Transactional
    public Role ensureTeacherRole(Organization organization) {
        Optional<Role> existing = roleRepository.findByOrganizationIdAndName(organization.getId(), "TEACHER");
        if (existing.isPresent()) {
            return existing.get();
        }

        Role teacherRole = Role.builder()
                .organization(organization)
                .name("TEACHER")
                .description("Teaching and assigned academic operations")
                .systemRole(true)
                .active(true)
                .build();
        teacherRole = roleRepository.save(teacherRole);
        final Role savedTeacherRole = teacherRole;

        List<Permission> permissions = permissionRepository.findAll().stream()
                .filter(permission -> TEACHER_CANONICAL_PERMISSIONS.contains(permission.getCode()))
                .toList();
        Set<String> availableCodes = permissions.stream()
                .map(Permission::getCode)
                .collect(java.util.stream.Collectors.toSet());
        if (!availableCodes.containsAll(TEACHER_CANONICAL_PERMISSIONS)) {
            Set<String> missingCodes = new HashSet<>(TEACHER_CANONICAL_PERMISSIONS);
            missingCodes.removeAll(availableCodes);
            throw new IllegalStateException("Cannot provision the Teacher role; permissions are missing: "
                    + String.join(", ", missingCodes));
        }

        Set<RolePermission> links = new HashSet<>();
        for (Permission permission : permissions) {
            links.add(RolePermission.builder()
                    .id(new RolePermissionId(savedTeacherRole.getId(), permission.getId()))
                    .role(savedTeacherRole)
                    .permission(permission)
                    .build());
        }
        savedTeacherRole.getRolePermissions().addAll(links);
        return roleRepository.save(savedTeacherRole);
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
