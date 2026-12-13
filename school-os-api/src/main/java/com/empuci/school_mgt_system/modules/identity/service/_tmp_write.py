import os

content = r'''package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.modules.identity.entity.*;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class RoleProvisioningService {
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;

    @Transactional
    public void provisionBuiltInRolesForNewOrg(Organization organization) {
        ensureRole(organization, \"SCHOOL_OWNER\", \"Full control over the organization and all school operations\", true, permsAllExcept(\"PARENT_PORTAL_VIEW\"));
        ensureRole(organization, \"PARENT\", \"Access to the parent's linked children and related information\", true, Set.of(\"PARENT_PORTAL_VIEW\", \"ACADEMIC_SESSION_VIEW\"));
        ensureRole(organization, \"SCHOOL_ADMINISTRATOR\", \"Administrative and operational management of the school\", true, Set.of());
        ensureRole(organization, \"PRINCIPAL\", \"Academic and school-wide operational oversight\", true, Set.of());
        ensureRole(organization, \"VICE_PRINCIPAL\", \"Academic and operational management with delegated authority\", true, Set.of());
        ensureRole(organization, \"TEACHER\", \"Teaching, assessment, attendance and assigned academic operations\", true, Set.of());
        ensureRole(organization, \"CLASS_TEACHER\", \"Teacher responsibilities plus class-level management\", true, Set.of());
        ensureRole(organization, \"ACCOUNTANT\", \"Fees, payments, receipts and financial reporting\", true, Set.of());
        ensureRole(organization, \"FRONT_DESK\", \"Front-office student, parent and basic school operations\", true, Set.of());
        ensureRole(organization, \"HR_MANAGER\", \"Staff and user administration\", true, Set.of());
        ensureRole(organization, \"LIBRARIAN\", \"Library operations\", true, Set.of());
        ensureRole(organization, \"STUDENT\", \"Access to the student's own academic and school information\", true, Set.of());
    }

    private Set<String> permsAllExcept(String... excluded) {
        Set<String> ex = new HashSet<>(Arrays.asList(excluded));
        List<Permission> all = permissionRepository.findAll();
        Set<String> codes = new HashSet<>();
        for (Permission p : all) {
            if (!ex.contains(p.getCode())) codes.add(p.getCode());
        }
        return codes;
    }

    private void ensureRole(Organization org, String name, String description, boolean systemRole, Set<String> permissionCodes) {
        Optional<Role> existing = roleRepository.findByOrganizationIdAndName(org.getId(), name);
        if (existing.isPresent()) return;
        Role role = Role.builder()
                .organization(org)
                .name(name)
                .description(description)
                .systemRole(systemRole)
                .active(true)
                .build();
        role = roleRepository.save(role);
        final Role saved = role;
        if (permissionCodes != null && !permissionCodes.isEmpty()) {
            List<Permission> permissions = permissionRepository.findAll().stream()
                    .filter(p -> permissionCodes.contains(p.getCode()))
                    .toList();
            for (Permission permission : permissions) {
                saved.getRolePermissions().add(RolePermission.builder()
                        .id(new RolePermissionId(saved.getId(), permission.getId()))
                        .role(saved)
                        .permission(permission)
                        .build());
            }
            roleRepository.save(saved);
        }
    }
}
'''

with open('RoleProvisioningService.java', 'w', encoding='utf-8') as f:
    f.write(content)
print('done')
