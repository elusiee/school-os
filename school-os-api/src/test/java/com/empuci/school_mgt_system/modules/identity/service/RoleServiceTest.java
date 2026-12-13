package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.modules.identity.dto.request.RoleUpsertRequest;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoleServiceTest {
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final PermissionRepository permissionRepository = mock(PermissionRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final RoleService roleService = new RoleService(roleRepository, permissionRepository, organizationRepository);

    private final UUID orgId = UUID.randomUUID();
    private final UUID roleId = UUID.randomUUID();

    @BeforeEach
    void setup() {
        TenantContext.setOrganizationId(orgId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private Role buildSystemRole(String name) {
        Organization org = mock(Organization.class);
        when(org.getId()).thenReturn(orgId);
        Role r = mock(Role.class);
        when(r.getId()).thenReturn(roleId);
        when(r.getOrganization()).thenReturn(org);
        when(r.getName()).thenReturn(name);
        when(r.isSystemRole()).thenReturn(true);
        when(r.isActive()).thenReturn(true);
        return r;
    }

    @Test
    void schoolOwner_cannot_be_renamed() {
        Role r = buildSystemRole("SCHOOL_OWNER");
        when(roleRepository.findById(roleId)).thenReturn(Optional.of(r));
        RoleUpsertRequest req = new RoleUpsertRequest("NEW_NAME", "desc", Set.of());
        assertThatThrownBy(() -> roleService.update(roleId, req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("School Owner role is protected");
    }

    @Test
    void schoolOwner_description_cannot_be_changed_via_update_path() {
        Role r = buildSystemRole("SCHOOL_OWNER");
        when(roleRepository.findById(roleId)).thenReturn(Optional.of(r));
        when(r.getDescription()).thenReturn("old");
        RoleUpsertRequest req = new RoleUpsertRequest("SCHOOL_OWNER", "new", Set.of());
        assertThatThrownBy(() -> roleService.update(roleId, req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("School Owner role is protected");
    }

    @Test
    void schoolOwner_permissions_cannot_be_changed() {
        Role r = buildSystemRole("SCHOOL_OWNER");
        when(roleRepository.findById(roleId)).thenReturn(Optional.of(r));
        RoleUpsertRequest req = new RoleUpsertRequest("SCHOOL_OWNER", null, Set.of("DASHBOARD_VIEW"));
        assertThatThrownBy(() -> roleService.update(roleId, req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("School Owner role is protected");
    }

    @Test
    void parent_cannot_be_renamed() {
        Role r = buildSystemRole("PARENT");
        when(roleRepository.findById(roleId)).thenReturn(Optional.of(r));
        RoleUpsertRequest req = new RoleUpsertRequest("NOT_PARENT", "desc", Set.of());
        assertThatThrownBy(() -> roleService.update(roleId, req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Parent role is protected");
    }

    @Test
    void parent_description_cannot_be_changed() {
        Role r = buildSystemRole("PARENT");
        when(roleRepository.findById(roleId)).thenReturn(Optional.of(r));
        when(r.getDescription()).thenReturn("old");
        RoleUpsertRequest req = new RoleUpsertRequest("PARENT", "new", Set.of());
        assertThatThrownBy(() -> roleService.update(roleId, req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Parent role is protected");
    }

    @Test
    void parent_permissions_cannot_be_changed() {
        Role r = buildSystemRole("PARENT");
        when(roleRepository.findById(roleId)).thenReturn(Optional.of(r));
        RoleUpsertRequest req = new RoleUpsertRequest("PARENT", null, Set.of("PARENT_PORTAL_VIEW"));
        assertThatThrownBy(() -> roleService.update(roleId, req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Parent role is protected");
    }

    @Test
    void system_roles_cannot_be_archived() {
        Role r = buildSystemRole("PARENT");
        when(roleRepository.findById(roleId)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> roleService.archive(roleId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("System roles cannot be deleted");
    }
}