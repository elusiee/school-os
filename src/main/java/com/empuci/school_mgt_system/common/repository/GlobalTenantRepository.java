package com.empuci.school_mgt_system.common.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.NoRepositoryBean;
import java.util.List;
import java.util.Optional;

@NoRepositoryBean
public interface GlobalTenantRepository<T, ID> extends JpaRepository<T, ID> {

    @Query("SELECT e FROM #{#entityName} e WHERE e.organization.id = ?#{T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()}")
    List<T> findAllActiveTenant();

    @Query("SELECT e FROM #{#entityName} e WHERE e.id = :id AND e.organization.id = ?#{T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()}")
    Optional<T> findByIdInActiveTenant(ID id);
}
