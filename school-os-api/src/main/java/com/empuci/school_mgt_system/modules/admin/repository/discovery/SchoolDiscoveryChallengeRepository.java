package com.empuci.school_mgt_system.modules.admin.repository.discovery;

import com.empuci.school_mgt_system.modules.admin.entity.discovery.SchoolDiscoveryChallenge;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SchoolDiscoveryChallengeRepository extends JpaRepository<SchoolDiscoveryChallenge, UUID> {

    /** Row lock serialises concurrent code attempts and resends for one email. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from SchoolDiscoveryChallenge c where c.emailHmac = :emailHmac")
    Optional<SchoolDiscoveryChallenge> findByEmailHmacForUpdate(@Param("emailHmac") String emailHmac);

    @Query("select c from SchoolDiscoveryChallenge c where c.emailHmac in :emailHmacs")
    List<SchoolDiscoveryChallenge> findByEmailHmacIn(@Param("emailHmacs") List<String> emailHmacs);

    @Modifying
    @Query("update SchoolDiscoveryChallenge c set c.revokedAt = :now "
            + "where c.id = :id and c.revokedAt is null")
    int revokeById(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying
    @Query("delete from SchoolDiscoveryChallenge c where c.expiresAt < :threshold")
    int deleteExpired(@Param("threshold") Instant threshold);
}
