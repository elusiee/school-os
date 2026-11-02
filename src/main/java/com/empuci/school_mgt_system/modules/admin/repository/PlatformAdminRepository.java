package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlatformAdminRepository extends JpaRepository<PlatformAdmin, UUID> {
    Optional<PlatformAdmin> findByEmail(String email);
    boolean existsByEmail(String email);

    @Query("""
        SELECT DISTINCT a
        FROM PlatformAdmin a
        LEFT JOIN FETCH a.roles r
        LEFT JOIN FETCH r.permissions
        WHERE a.id = :id
    """)
    Optional<PlatformAdmin> findByIdWithAuthorization(@Param("id") UUID id);

}
