package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformAdminCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformRoleUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformAdminSummaryResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPermissionResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformRoleResponse;
import com.empuci.school_mgt_system.modules.admin.entity.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PlatformAdminManagerService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;

    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformAdminSummaryResponse> getAllAdmins() {
        List<PlatformAdmin> admins = adminEntityManager.createQuery(
                        "SELECT a FROM PlatformAdmin a ORDER BY a.createdAt DESC", PlatformAdmin.class)
                .getResultList();

        List<PlatformAdminSummaryResponse> responses = new ArrayList<>();
        for (PlatformAdmin admin : admins) {
            responses.add(mapToSummaryResponse(admin));
        }
        return responses;
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformAdminSummaryResponse createAdmin(PlatformAdminCreateRequest request) {
        PlatformAdmin admin = PlatformAdmin.builder()
                .email(request.email())
                .passwordHash(passwordEncoder.encode(request.password()))
                .firstName(request.firstName())
                .lastName(request.lastName())
                .status("ACTIVE")
                .build();

        adminEntityManager.persist(admin);

        // Bind composite platform_admin_roles entities explicitly
        for (UUID roleId : request.roleIds()) {
            PlatformRole role = adminEntityManager.find(PlatformRole.class, roleId);
            if (role != null) {
                PlatformAdminRole assignment = new PlatformAdminRole();
                assignment.setId(new PlatformAdminRoleId(admin.getId(), roleId));
                assignment.setAdmin(admin);
                assignment.setRole(role);
                adminEntityManager.persist(assignment);
            }
        }

        return mapToSummaryResponse(admin);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void updateAdminStatus(UUID adminId, String status) {
        PlatformAdmin admin = adminEntityManager.find(PlatformAdmin.class, adminId);
        if (admin != null) {
            admin.setStatus(status);
            admin.setUpdatedAt(OffsetDateTime.now());
            adminEntityManager.merge(admin);
        }
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformRoleResponse createPlatformRole(PlatformRoleUpsertRequest request) {
        PlatformRole role = PlatformRole.builder()
                .name(request.name())
                .code(request.code().toUpperCase())
                .description(request.description())
                .isSystemRole(false)
                .build();

        adminEntityManager.persist(role);

        if (request.permissionIds() != null) {
            for (UUID permId : request.permissionIds()) {
                PlatformPermission perm = adminEntityManager.find(PlatformPermission.class, permId);
                if (perm != null) {
                    PlatformRolePermission link = new PlatformRolePermission();
                    link.setId(new PlatformRolePermissionId(role.getId(), permId));
                    link.setRole(role);
                    link.setPermission(perm);
                    adminEntityManager.persist(link);
                }
            }
        }
        adminEntityManager.flush();
        return mapToRoleResponse(role, countPermissionsForRole(role.getId()));
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformPermissionResponse> getAllPermissions() {
        return adminEntityManager.createQuery("SELECT p FROM PlatformPermission p", PlatformPermission.class)
                .getResultList()
                .stream()
                .map(PlatformAdminManagerService::mapToPermissionResponse)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformRoleResponse> getAllRoles() {
        return adminEntityManager.createQuery("SELECT r FROM PlatformRole r", PlatformRole.class)
                .getResultList()
                .stream()
                .map(role -> mapToRoleResponse(role, countPermissionsForRole(role.getId())))
                .toList();
    }

    private long countPermissionsForRole(UUID roleId) {
        return adminEntityManager.createQuery(
                        "SELECT COUNT(rp) FROM PlatformRolePermission rp WHERE rp.id.roleId = :roleId",
                        Long.class)
                .setParameter("roleId", roleId)
                .getSingleResult();
    }

    private static PlatformRoleResponse mapToRoleResponse(PlatformRole role, long permissionCount) {
        return new PlatformRoleResponse(
                role.getId(),
                role.getName(),
                role.getCode(),
                role.getDescription(),
                role.getIsSystemRole(),
                role.getCreatedAt(),
                role.getUpdatedAt(),
                permissionCount
        );
    }

    private static PlatformPermissionResponse mapToPermissionResponse(PlatformPermission permission) {
        return new PlatformPermissionResponse(
                permission.getId(),
                permission.getCode(),
                permission.getDescription(),
                permission.getCreatedAt()
        );
    }

    private PlatformAdminSummaryResponse mapToSummaryResponse(PlatformAdmin admin) {
        List<PlatformRole> roles = adminEntityManager.createQuery(
                        "SELECT ar.role FROM PlatformAdminRole ar WHERE ar.id.adminId = :adminId", PlatformRole.class)
                .setParameter("adminId", admin.getId())
                .getResultList();

        Set<String> roleCodes = roles.stream().map(PlatformRole::getCode).collect(Collectors.toSet());

        boolean twoFactorEnabled = Boolean.TRUE.equals(adminEntityManager.createQuery(
                        "SELECT COUNT(t) > 0 FROM PlatformAdminTwoFactorAuth t WHERE t.adminId = :adminId AND t.enabled = true",
                        Boolean.class)
                .setParameter("adminId", admin.getId())
                .getSingleResult());

        return new PlatformAdminSummaryResponse(
                admin.getId(), admin.getEmail(), admin.getFirstName(), admin.getLastName(),
                admin.getStatus(), admin.getLastLoginAt(), roleCodes, admin.getCreatedAt(), twoFactorEnabled
        );
    }

    /**
     * Updates the fine-grained platform permissions assigned to a specific administrative role.
     * It safely handles synchronization by flushing out old records and writing the new assignment matrix.
     */
    @Transactional(transactionManager = "adminTransactionManager")
    public void updateRolePermissions(UUID roleId, com.empuci.school_mgt_system.modules.admin.dto.request.PlatformRolePermissionsUpdateRequest request) {
        PlatformRole role = adminEntityManager.find(PlatformRole.class, roleId);
        if (role == null) {
            throw new com.empuci.school_mgt_system.common.exception.ResourceNotFoundException("Target platform administrative role not found.");
        }

        if (role.getIsSystemRole()) {
            throw new IllegalStateException("System roles (like SUPER_ADMIN) are protected and their permissions cannot be altered.");
        }

        // 1. Flush existing permission attachments for this role context
        adminEntityManager.createQuery("DELETE FROM PlatformRolePermission rp WHERE rp.id.roleId = :roleId")
                .setParameter("roleId", roleId)
                .executeUpdate();

        // 2. Attach new permission matrix parameters securely
        for (UUID permId : request.permissionIds()) {
            PlatformPermission permission = adminEntityManager.find(PlatformPermission.class, permId);
            if (permission == null) {
                throw new com.empuci.school_mgt_system.common.exception.ResourceNotFoundException("Platform permission reference not found for ID: " + permId);
            }

            PlatformRolePermission rolePermission = new PlatformRolePermission();
            rolePermission.setId(new PlatformRolePermissionId(roleId, permId));
            rolePermission.setRole(role);
            rolePermission.setPermission(permission);

            adminEntityManager.persist(rolePermission);
        }

        role.setUpdatedAt(OffsetDateTime.now());
        adminEntityManager.merge(role);
    }

    /**
     * Retrieves all fine-grained platform permissions currently attached to a target role.
     * Keeps database traversal query concerns isolated within the Service boundary layer.
     */
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformPermissionResponse> getPermissionsByRoleId(UUID roleId) {
        // First check if the role actually exists
        PlatformRole role = adminEntityManager.find(PlatformRole.class, roleId);
        if (role == null) {
            throw new com.empuci.school_mgt_system.common.exception.ResourceNotFoundException(
                    "Target platform administrative role not found.");
        }

        return adminEntityManager.createQuery(
                        "SELECT rp.permission FROM PlatformRolePermission rp WHERE rp.id.roleId = :roleId",
                        PlatformPermission.class)
                .setParameter("roleId", roleId)
                .getResultList()
                .stream()
                .map(PlatformAdminManagerService::mapToPermissionResponse)
                .toList();
    }

}
