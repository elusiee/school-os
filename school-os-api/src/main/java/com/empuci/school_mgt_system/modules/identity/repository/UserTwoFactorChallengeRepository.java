package com.empuci.school_mgt_system.modules.identity.repository;

import com.empuci.school_mgt_system.modules.identity.entity.UserTwoFactorChallenge;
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
public interface UserTwoFactorChallengeRepository
        extends JpaRepository<UserTwoFactorChallenge, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from UserTwoFactorChallenge c "
            + "where c.tokenHash = :tokenHash and c.domain = :domain")
    Optional<UserTwoFactorChallenge> findForUpdate(@Param("tokenHash") String tokenHash,
                                                   @Param("domain") String domain);

    @Modifying(flushAutomatically = true)
    @Query("update UserTwoFactorChallenge c set c.consumedAt = :now "
            + "where c.userId = :userId and c.purpose = :purpose and c.consumedAt is null")
    int invalidateActive(@Param("userId") UUID userId,
                         @Param("purpose") String purpose,
                         @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("delete from UserTwoFactorChallenge c where c.expiresAt < :threshold")
    int purgeExpired(@Param("threshold") Instant threshold);
}
