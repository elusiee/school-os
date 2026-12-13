package com.empuci.school_mgt_system.modules.careers.candidate.repository;

import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateRefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerCandidateRefreshTokenRepository extends JpaRepository<CareerCandidateRefreshToken, UUID> {
    Optional<CareerCandidateRefreshToken> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from CareerCandidateRefreshToken t where t.tokenHash = :tokenHash")
    Optional<CareerCandidateRefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    List<CareerCandidateRefreshToken> findByCandidateId(UUID candidateId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update CareerCandidateRefreshToken t set t.revokedAt = :revokedAt where t.tokenFamily = :family and t.revokedAt is null")
    int revokeFamily(@Param("family") UUID family, @Param("revokedAt") Instant revokedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update CareerCandidateRefreshToken t set t.revokedAt = :revokedAt where t.candidate.id = :candidateId and t.revokedAt is null")
    int revokeAllForCandidate(@Param("candidateId") UUID candidateId, @Param("revokedAt") Instant revokedAt);
}
