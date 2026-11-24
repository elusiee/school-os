package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdminRecoveryCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface PlatformAdminRecoveryCodeRepository
        extends JpaRepository<PlatformAdminRecoveryCode, UUID> {

    List<PlatformAdminRecoveryCode> findByAdminIdAndConsumedAtIsNull(UUID adminId);

    long countByAdminIdAndConsumedAtIsNull(UUID adminId);

    @Modifying(flushAutomatically = true)
    @Query("update PlatformAdminRecoveryCode c set c.consumedAt = :now "
            + "where c.id = :id and c.consumedAt is null")
    int consume(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("delete from PlatformAdminRecoveryCode c where c.adminId = :adminId")
    int deleteAllForAdmin(@Param("adminId") UUID adminId);
}
