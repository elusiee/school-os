package com.empuci.school_mgt_system.modules.admin.repository.discovery;

import com.empuci.school_mgt_system.modules.admin.entity.discovery.SchoolDiscoverySession;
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
public interface SchoolDiscoverySessionRepository extends JpaRepository<SchoolDiscoverySession, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SchoolDiscoverySession s where s.id = :id")
    Optional<SchoolDiscoverySession> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Single atomic statement that enforces every single-use condition at once.
     * Row locking means exactly one concurrent caller can ever return 1.
     */
    @Modifying
    @Query("update SchoolDiscoverySession s set s.consumedAt = :now "
            + "where s.id = :id "
            + "and s.emailHmac = :emailHmac "
            + "and s.tokenHash = :tokenHash "
            + "and s.consumedAt is null "
            + "and s.revokedAt is null "
            + "and s.expiresAt > :now")
    int consumeAtomically(@Param("id") UUID id,
                          @Param("emailHmac") String emailHmac,
                          @Param("tokenHash") String tokenHash,
                          @Param("now") Instant now);

    @Modifying
    @Query("update SchoolDiscoverySession s set s.revokedAt = :now "
            + "where s.challenge.id = :challengeId and s.revokedAt is null")
    int revokeForChallenge(@Param("challengeId") UUID challengeId, @Param("now") Instant now);

    @Modifying
    @Query("delete from SchoolDiscoverySession s where s.expiresAt < :threshold")
    int deleteExpired(@Param("threshold") Instant threshold);
}
