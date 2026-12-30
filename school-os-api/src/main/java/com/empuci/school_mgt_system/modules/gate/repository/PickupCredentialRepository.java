package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.PickupCredential;
import com.empuci.school_mgt_system.modules.gate.enums.PickupAuthorizationStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;
import java.time.Instant;

public interface PickupCredentialRepository extends JpaRepository<PickupCredential, UUID> {

    boolean existsByCredentialId(String credentialId);

    @Modifying
    @Query("""
        UPDATE PickupCredential c SET c.status = :revokedStatus
        WHERE c.authorization.id = :authorizationId AND c.status = :activeStatus
        """)
    int revokeActiveForAuthorization(
            @Param("authorizationId") UUID authorizationId,
            @Param("activeStatus") PickupCredentialStatus activeStatus,
            @Param("revokedStatus") PickupCredentialStatus revokedStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT c
        FROM PickupCredential c
        JOIN FETCH c.authorization a
        WHERE c.credentialId = :credentialId
          AND c.organization.id = :organizationId
          AND a.organization.id = :organizationId
          AND a.branch.id = :branchId
    """)
    java.util.Optional<PickupCredential> findForUpdate(
            @Param("credentialId") String credentialId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);

    @Query("""
        SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END
        FROM PickupCredential c
        JOIN c.authorization a
        WHERE a.id = :authorizationId
          AND c.organization.id = :organizationId
          AND a.organization.id = :organizationId
          AND a.branch.id = :branchId
          AND a.parentUser.id = :parentUserId
          AND a.studentProfile.id = :studentId
          AND a.authorizationStatus = :activeAuthorizationStatus
          AND a.validFrom <= :now
          AND a.expiresAt > :now
          AND c.status = :activeCredentialStatus
          AND c.credentialType = :credentialType
          AND c.usedAt IS NULL
          AND c.expiresAt > :now
          AND c.attempts < :maxAttempts
          AND c.encryptedSecret IS NOT NULL
        """)
    boolean existsRecoverableForParent(
            @Param("authorizationId") UUID authorizationId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("parentUserId") UUID parentUserId,
            @Param("studentId") UUID studentId,
            @Param("activeAuthorizationStatus") PickupAuthorizationStatus activeAuthorizationStatus,
            @Param("activeCredentialStatus") PickupCredentialStatus activeCredentialStatus,
            @Param("credentialType") PickupCredentialType credentialType,
            @Param("now") Instant now,
            @Param("maxAttempts") int maxAttempts);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT c
        FROM PickupCredential c
        JOIN FETCH c.authorization a
        JOIN FETCH a.branch
        WHERE a.id = :authorizationId
          AND c.organization.id = :organizationId
          AND a.organization.id = :organizationId
          AND a.branch.id = :branchId
          AND a.parentUser.id = :parentUserId
          AND a.studentProfile.id = :studentId
          AND a.authorizationStatus = :activeAuthorizationStatus
          AND a.validFrom <= :now
          AND a.expiresAt > :now
          AND c.status = :activeCredentialStatus
          AND c.credentialType = :credentialType
          AND c.usedAt IS NULL
          AND c.expiresAt > :now
          AND c.attempts < :maxAttempts
          AND c.encryptedSecret IS NOT NULL
        """)
    java.util.Optional<PickupCredential> findRecoverableForParent(
            @Param("authorizationId") UUID authorizationId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("parentUserId") UUID parentUserId,
            @Param("studentId") UUID studentId,
            @Param("activeAuthorizationStatus") PickupAuthorizationStatus activeAuthorizationStatus,
            @Param("activeCredentialStatus") PickupCredentialStatus activeCredentialStatus,
            @Param("credentialType") PickupCredentialType credentialType,
            @Param("now") Instant now,
            @Param("maxAttempts") int maxAttempts);
}
