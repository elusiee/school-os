package com.empuci.school_mgt_system.modules.organization.repository;

import com.empuci.school_mgt_system.common.repository.GlobalTenantRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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

    /** Clears the main-branch flag in one statement before a new default is set. */
    @Modifying
    @Query(value = """
        UPDATE branches
        SET is_default = FALSE
        WHERE organization_id = :organizationId
          AND id <> :branchId
          AND is_default = TRUE
        """, nativeQuery = true)
    int clearOtherDefaultBranches(@Param("organizationId") UUID organizationId, @Param("branchId") UUID branchId);
}
