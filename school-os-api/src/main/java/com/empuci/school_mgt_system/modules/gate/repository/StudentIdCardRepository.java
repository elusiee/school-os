package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.StudentIdCard;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface StudentIdCardRepository extends JpaRepository<StudentIdCard, UUID> {
    Optional<StudentIdCard> findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
            UUID organizationId, UUID branchId, UUID studentProfileId);

    Optional<StudentIdCard> findByOrganizationIdAndBranchIdAndTokenHashAndRevokedAtIsNull(
            UUID organizationId, UUID branchId, String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select card
            from StudentIdCard card
            where card.organizationId = :organizationId
              and card.branchId = :branchId
              and card.tokenHash = :tokenHash
              and card.revokedAt is null
            """)
    Optional<StudentIdCard> findActiveForUpdate(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("tokenHash") String tokenHash);

    long countByOrganizationIdAndBranchIdAndStudentProfileId(UUID organizationId, UUID branchId, UUID studentProfileId);
}
