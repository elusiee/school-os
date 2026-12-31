package com.empuci.school_mgt_system.common.modulesettings;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationModuleSettingRepository extends JpaRepository<OrganizationModuleSetting, UUID> {
    Optional<OrganizationModuleSetting> findByOrganizationIdAndModuleCode(UUID organizationId, ManagedModule moduleCode);
    List<OrganizationModuleSetting> findByOrganizationId(UUID organizationId);
}
