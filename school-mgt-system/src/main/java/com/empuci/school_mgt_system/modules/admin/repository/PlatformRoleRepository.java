package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlatformRoleRepository extends JpaRepository<PlatformRole, UUID> {
    Optional<PlatformRole> findByCode(String code);
    boolean existsByCode(String code);
    /**
     * Directly extracts the fully loaded PlatformRole entities for a given admin ID,
     * traversing your custom composite bridge table.
     */
    @Query("SELECT ar.role FROM PlatformAdminRole ar WHERE ar.id.adminId = :adminId")
    List<PlatformRole> findRolesByAdminId(@Param("adminId") UUID adminId);

}
