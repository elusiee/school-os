package com.empuci.school_mgt_system.modules.identity.repository;

import com.empuci.school_mgt_system.modules.identity.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoleRepository extends JpaRepository<Role, UUID> {
    Optional<Role> findByOrganizationIdAndName(UUID organizationId, String name);
    List<Role> findByOrganizationId(UUID organizationId);
    List<Role> findByOrganizationIdAndActiveTrueOrderBySystemRoleDescNameAsc(UUID organizationId);
    List<Role> findByOrganizationIdAndIdIn(UUID organizationId, Collection<UUID> ids);
}
