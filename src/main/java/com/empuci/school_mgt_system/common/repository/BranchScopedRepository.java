package com.empuci.school_mgt_system.common.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.NoRepositoryBean;
import java.util.List;
import java.util.Optional;

@NoRepositoryBean
public interface BranchScopedRepository<T, ID> extends JpaRepository<T, ID> {

    @Query("SELECT e FROM #{#entityName} e WHERE e.organization.id = ?#{T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()} " +
            "AND (?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()} IS NULL " +
            "OR e.branch.id = ?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()})")
    List<T> findAllInActiveBranch();

    @Query("SELECT e FROM #{#entityName} e WHERE e.id = :id " +
            "AND e.organization.id = ?#{T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()} " +
            "AND (?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()} IS NULL " +
            "OR e.branch.id = ?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()})")
    Optional<T> findByIdInActiveBranch(ID id);
}
