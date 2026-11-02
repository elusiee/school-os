package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Set;
import java.util.UUID;

/** Resolves an ADMIN's permission codes through admin -> roles -> permissions. */
public interface PlatformAdminPermissionRepository extends JpaRepository<PlatformAdmin, UUID> {

    @Query("""
        SELECT DISTINCT p.code
        FROM PlatformAdmin a
        JOIN a.roles r
        JOIN r.permissions p
        WHERE a.id = :adminId
    """)
    Set<String> findPermissionCodesByAdminId(@Param("adminId") UUID adminId);
}
