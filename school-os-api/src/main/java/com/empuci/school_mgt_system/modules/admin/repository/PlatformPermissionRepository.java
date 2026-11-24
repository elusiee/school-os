package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformPermission;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlatformPermissionRepository extends JpaRepository<PlatformPermission, UUID> {
    Optional<PlatformPermission> findByCode(String code);
    boolean existsByCode(String code);

    /**
     * Directly extracts the fully loaded PlatformPermission entities for a given role ID,
     * traversing your custom composite bridge table.
     */
    @Query("SELECT ap.permission FROM PlatformRolePermission ap WHERE ap.id.roleId = :roleId")
    List<PlatformPermission> findPermissionsByRoleId(@Param("roleId") UUID roleId);
}
