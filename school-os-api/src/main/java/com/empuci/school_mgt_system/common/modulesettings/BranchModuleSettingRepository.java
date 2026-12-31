package com.empuci.school_mgt_system.common.modulesettings;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BranchModuleSettingRepository extends JpaRepository<BranchModuleSetting, UUID> {
    Optional<BranchModuleSetting> findByOrganizationIdAndBranchIdAndModuleCode(
            UUID organizationId, UUID branchId, ManagedModule moduleCode);

    List<BranchModuleSetting> findByOrganizationIdAndBranchId(UUID organizationId, UUID branchId);

    List<BranchModuleSetting> findByOrganizationIdAndModuleCode(UUID organizationId, ManagedModule moduleCode);
}
