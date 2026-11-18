package com.empuci.school_mgt_system.modules.identity.repository;

import com.empuci.school_mgt_system.modules.identity.entity.UserTwoFactorRecoveryCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface UserTwoFactorRecoveryCodeRepository
        extends JpaRepository<UserTwoFactorRecoveryCode, UUID> {

    List<UserTwoFactorRecoveryCode> findByUserIdAndConsumedAtIsNull(UUID userId);

    long countByUserIdAndConsumedAtIsNull(UUID userId);

    /**
     * Atomic single-use consumption. The {@code consumed_at IS NULL} predicate
     * guarantees two concurrent requests cannot both consume the same row.
     */
    @Modifying(flushAutomatically = true)
    @Query("update UserTwoFactorRecoveryCode c set c.consumedAt = :now "
            + "where c.id = :id and c.consumedAt is null")
    int consume(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("delete from UserTwoFactorRecoveryCode c where c.userId = :userId")
    int deleteAllForUser(@Param("userId") UUID userId);
}
