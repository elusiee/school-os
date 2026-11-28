package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.EntitlementOverride;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface EntitlementOverrideRepository extends JpaRepository<EntitlementOverride, UUID> {

    @Query("""
        select o from EntitlementOverride o
        where o.organizationId = :organizationId
          and o.active = true
          and (o.expiresAt is null or o.expiresAt > :now)
        order by o.createdAt desc
        """)
    List<EntitlementOverride> findActive(@Param("organizationId") UUID organizationId,
                                         @Param("now") OffsetDateTime now);
}
