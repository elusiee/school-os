package com.empuci.school_mgt_system.modules.identity.repository;

import com.empuci.school_mgt_system.modules.identity.entity.EmailVerificationToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, UUID> {

    @Query("""
            SELECT t FROM EmailVerificationToken t
            WHERE t.organization.id = :organizationId
              AND t.tokenHash = :tokenHash
              AND t.consumedAt IS NULL
            """)
    Optional<EmailVerificationToken> findByOrganizationIdAndTokenHashAndConsumedAtIsNull(
            @Param("organizationId") UUID organizationId,
            @Param("tokenHash") String tokenHash);

    /** True only for accounts issued a school-registration verification link. */
    boolean existsByUserId(UUID userId);

    List<EmailVerificationToken> findByUserIdAndConsumedAtIsNull(UUID userId);
}
