package com.empuci.school_mgt_system.modules.identity.repository;

import com.empuci.school_mgt_system.modules.identity.entity.UserTwoFactorAuth;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserTwoFactorAuthRepository extends JpaRepository<UserTwoFactorAuth, UUID> {

    Optional<UserTwoFactorAuth> findByUserIdAndOrganizationId(UUID userId, UUID organizationId);

    /**
     * Serialises TOTP replay checks: concurrent requests read the same row
     * under a row lock, so only one can advance {@code lastAcceptedTimeStep}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from UserTwoFactorAuth a "
            + "where a.userId = :userId and a.organizationId = :organizationId")
    Optional<UserTwoFactorAuth> findForUpdate(@Param("userId") UUID userId,
                                              @Param("organizationId") UUID organizationId);

    @Modifying(flushAutomatically = true)
    @Query("delete from UserTwoFactorAuth a where a.userId = :userId")
    int deleteForUser(@Param("userId") UUID userId);
}
