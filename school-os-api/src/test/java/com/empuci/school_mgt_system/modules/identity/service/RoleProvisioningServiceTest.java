package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoleProvisioningServiceTest {

    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PermissionRepository permissionRepository;

    private RoleProvisioningService service;

    private final UUID orgId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new RoleProvisioningService(roleRepository, permissionRepository);
    }

    private Organization org() {
        return Organization.builder().id(orgId).slug("t").name("T").build();
    }

    @Test
    void schoolOwner_gets_all_permissions_except_parent_portal_view() {
        Organization org = org();
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> {
            Role r = inv.getArgument(0);
            if (r.getId() == null) r.setId(UUID.randomUUID());
            return r;
        });
        // build a catalog with a few perms including PARENT_PORTAL_VIEW
        List<Permission> catalog = new ArrayList<>();
        catalog.add(Permission.builder().id(UUID.randomUUID()).code("DASHBOARD_VIEW").build());
        catalog.add(Permission.builder().id(UUID.randomUUID()).code("PARENT_PORTAL_VIEW").build());
        catalog.add(Permission.builder().id(UUID.randomUUID()).code("ACADEMIC_SESSION_VIEW").build());
        when(permissionRepository.findAll()).thenReturn(catalog);

        Role created = service.createSchoolOwnerRole(org);

        assertEquals("SCHOOL_OWNER", created.getName());
        assertTrue(created.isSystemRole());
        // should have attached 2 perms (all except PARENT_PORTAL_VIEW)
        assertEquals(2, created.getRolePermissions().size());
        var codes = created.getRolePermissions().stream()
                .map(rp -> rp.getPermission().getCode())
                .sorted()
                .toList();
        assertEquals(List.of("ACADEMIC_SESSION_VIEW", "DASHBOARD_VIEW"), codes);
        assertFalse(codes.contains("PARENT_PORTAL_VIEW"));
    }

    @Test
    void parent_gets_exactly_canonical_13_permissions() {
        Organization org = org();
        when(roleRepository.findByOrganizationIdAndName(orgId, "PARENT")).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> {
            Role r = inv.getArgument(0);
            if (r.getId() == null) r.setId(UUID.randomUUID());
            return r;
        });
        // catalog contains all 13 plus extras
        List<Permission> catalog = new ArrayList<>();
        List<String> canonical = List.of(
                "RESULT_VIEW", "RESULT_PRINT", "ATTENDANCE_VIEW",
                "FEE_VIEW", "PAYMENT_VIEW",
                "RECEIPT_VIEW", "RECEIPT_PRINT",
                "ANNOUNCEMENT_VIEW", "MESSAGE_VIEW", "MESSAGE_SEND", "NOTIFICATION_VIEW",
                "PARENT_PORTAL_VIEW", "ACADEMIC_SESSION_VIEW"
        );
        for (String c : canonical) catalog.add(Permission.builder().id(UUID.randomUUID()).code(c).build());
        catalog.add(Permission.builder().id(UUID.randomUUID()).code("DASHBOARD_VIEW").build()); // extra, must not be included
        when(permissionRepository.findAll()).thenReturn(catalog);

        Role created = service.ensureParentRole(org);

        assertEquals("PARENT", created.getName());
        assertTrue(created.isSystemRole());
        assertTrue(created.isActive());
        assertEquals(13, created.getRolePermissions().size());
        var codes = created.getRolePermissions().stream()
                .map(rp -> rp.getPermission().getCode())
                .sorted()
                .toList();
        assertEquals(List.of(
                "ACADEMIC_SESSION_VIEW", "ANNOUNCEMENT_VIEW", "ATTENDANCE_VIEW", "FEE_VIEW",
                "MESSAGE_SEND", "MESSAGE_VIEW", "NOTIFICATION_VIEW", "PARENT_PORTAL_VIEW",
                "PAYMENT_VIEW", "RECEIPT_PRINT", "RECEIPT_VIEW", "RESULT_PRINT", "RESULT_VIEW"
        ), codes);
    }

    @Test
    void ensureParentRole_twice_does_not_create_duplicate_roles_or_links_when_already_exists() {
        Organization org = org();
        Role existing = Role.builder().id(UUID.randomUUID()).organization(org).name("PARENT").systemRole(true).active(true).build();
        when(roleRepository.findByOrganizationIdAndName(orgId, "PARENT")).thenReturn(Optional.of(existing));

        Role r1 = service.ensureParentRole(org);
        Role r2 = service.ensureParentRole(org);

        assertSame(existing, r1);
        assertSame(existing, r2);
        verify(roleRepository, never()).save(any(Role.class));
        verify(permissionRepository, never()).findAll();
    }

    @Test
    void ensureParentRole_does_not_modify_existing_parent_with_different_perms() {
        Organization org = org();
        Role existing = Role.builder().id(UUID.randomUUID()).organization(org).name("PARENT").systemRole(true).active(true).build();
        // simulate existing has some perms
        when(roleRepository.findByOrganizationIdAndName(orgId, "PARENT")).thenReturn(Optional.of(existing));

        Role result = service.ensureParentRole(org);

        assertSame(existing, result);
        // must not change/save
        verify(roleRepository, never()).save(any(Role.class));
    }

    @Test
    void teacherRole_getsExactlyTheCanonicalThirtyPermissions() {
        Organization org = org();
        when(roleRepository.findByOrganizationIdAndName(orgId, "TEACHER")).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> {
            Role role = inv.getArgument(0);
            if (role.getId() == null) role.setId(UUID.randomUUID());
            return role;
        });
        List<Permission> catalog = new ArrayList<>();
        for (String code : RoleProvisioningService.TEACHER_CANONICAL_PERMISSIONS) {
            catalog.add(Permission.builder().id(UUID.randomUUID()).code(code).build());
        }
        catalog.add(Permission.builder().id(UUID.randomUUID()).code("PARENT_VIEW").build());
        when(permissionRepository.findAll()).thenReturn(catalog);

        Role created = service.ensureTeacherRole(org);

        Set<String> codes = created.getRolePermissions().stream()
                .map(rolePermission -> rolePermission.getPermission().getCode())
                .collect(java.util.stream.Collectors.toSet());
        assertTrue(created.isSystemRole());
        assertEquals(30, codes.size());
        assertEquals(RoleProvisioningService.TEACHER_CANONICAL_PERMISSIONS, codes);
    }

    @Test
    void ensureTeacherRole_failsExplicitlyWhenThePermissionCatalogIsIncomplete() {
        Organization org = org();
        when(roleRepository.findByOrganizationIdAndName(orgId, "TEACHER")).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> {
            Role role = inv.getArgument(0);
            if (role.getId() == null) role.setId(UUID.randomUUID());
            return role;
        });
        when(permissionRepository.findAll()).thenReturn(List.of(
                Permission.builder().id(UUID.randomUUID()).code("DASHBOARD_VIEW").build()));

        IllegalStateException error = assertThrows(
                IllegalStateException.class, () -> service.ensureTeacherRole(org));

        assertTrue(error.getMessage().contains("permissions are missing"));
    }
}
