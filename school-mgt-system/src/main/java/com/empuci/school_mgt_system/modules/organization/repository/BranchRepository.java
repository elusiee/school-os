package com.empuci.school_mgt_system.modules.organization.repository;

import com.empuci.school_mgt_system.common.repository.GlobalTenantRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BranchRepository extends GlobalTenantRepository<Branch, UUID> {
    List<Branch> findByOrganizationId(UUID organizationId);
    Optional<Branch> findByIdAndOrganizationId(UUID id, UUID organizationId);
    boolean existsByOrganizationIdAndIsDefault(UUID organizationId, boolean isDefault);
    Optional<Branch> findFirstByOrganizationIdAndIsDefaultTrue(UUID organizationId);

    boolean existsByIdAndOrganizationId(UUID branchId, UUID organizationId);

    boolean existsByOrganizationIdAndCode(UUID organizationId, String code);

    boolean existsByOrganizationIdAndCodeAndIdNot(UUID organizationId, String code, UUID id);
}
