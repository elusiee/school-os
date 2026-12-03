package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.PickupCredential;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface PickupCredentialRepository extends JpaRepository<PickupCredential, UUID> {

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
}
