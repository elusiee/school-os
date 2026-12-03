package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.PickupAuthorization;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface PickupAuthorizationRepository extends JpaRepository<PickupAuthorization, UUID> {

    Page<PickupAuthorization> findByOrganizationIdAndBranchIdAndParentUserIdAndStudentProfileIdOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, UUID parentUserId, UUID studentProfileId, Pageable pageable);

    @Query("""
        SELECT a FROM PickupAuthorization a
        WHERE a.organization.id = :organizationId
          AND a.branch.id = :branchId
          AND a.parentUser.id = :parentUserId
          AND a.studentProfile.id = :studentId
          AND ((a.createdAt >= :from AND a.createdAt < :to)
               OR (a.cancelledAt >= :from AND a.cancelledAt < :to))
        ORDER BY a.createdAt DESC
        """)
    Page<PickupAuthorization> findParentStudentAuthorizations(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("parentUserId") UUID parentUserId,
            @Param("studentId") UUID studentId,
            @Param("from") java.time.Instant from,
            @Param("to") java.time.Instant to,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT a
        FROM PickupAuthorization a
        WHERE a.id = :id
          AND a.organization.id = :organizationId
          AND a.branch.id = :branchId
    """)
    java.util.Optional<PickupAuthorization> findForUpdate(
            @Param("id") UUID id,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT a FROM PickupAuthorization a
        WHERE a.id = :id AND a.organization.id = :organizationId AND a.parentUser.id = :parentUserId
        """)
    java.util.Optional<PickupAuthorization> findParentAuthorizationForUpdate(
            @Param("id") UUID id,
            @Param("organizationId") UUID organizationId,
            @Param("parentUserId") UUID parentUserId);
}
