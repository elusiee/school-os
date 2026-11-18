package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdminChallenge;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlatformAdminChallengeRepository
        extends JpaRepository<PlatformAdminChallenge, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PlatformAdminChallenge c "
            + "where c.tokenHash = :tokenHash and c.domain = :domain")
    Optional<PlatformAdminChallenge> findForUpdate(@Param("tokenHash") String tokenHash,
                                                   @Param("domain") String domain);

    @Modifying(flushAutomatically = true)
    @Query("update PlatformAdminChallenge c set c.consumedAt = :now "
            + "where c.adminId = :adminId and c.purpose = :purpose and c.consumedAt is null")
    int invalidateActive(@Param("adminId") UUID adminId,
                         @Param("purpose") String purpose,
                         @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("delete from PlatformAdminChallenge c where c.expiresAt < :threshold")
    int purgeExpired(@Param("threshold") Instant threshold);
}
