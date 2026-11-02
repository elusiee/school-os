package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformRefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlatformRefreshTokenRepository extends JpaRepository<PlatformRefreshToken, UUID> {

    Optional<PlatformRefreshToken> findByTokenHash(String tokenHash);

    // Used during logout to revoke a specific active session token
    @Modifying
    @Transactional(transactionManager = "adminTransactionManager")
    @Query("UPDATE PlatformRefreshToken r SET r.revokedAt = :now WHERE r.tokenHash = :tokenHash AND r.revokedAt IS NULL")
    int revokeToken(@Param("tokenHash") String tokenHash, @Param("now") Instant now);

    // Background housekeeping: delete records that have been expired or revoked for over a week
    @Modifying
    @Query("DELETE FROM PlatformRefreshToken r WHERE r.expiresAt < :threshold OR r.revokedAt < :threshold")
    void purgeExpiredTokens(@Param("threshold") Instant threshold);

    List<PlatformRefreshToken> findByAdminId(UUID adminId);

    void deleteAllByAdminId(UUID adminId);
}
