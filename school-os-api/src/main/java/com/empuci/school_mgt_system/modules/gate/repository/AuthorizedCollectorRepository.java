package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.AuthorizedCollector;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface AuthorizedCollectorRepository extends JpaRepository<AuthorizedCollector, UUID> {

    java.util.Optional<AuthorizedCollector> findFirstByAuthorization_IdAndOrganizationIdAndBranchIdAndStudentProfileIdAndParentUserIdAndIsActiveTrue(
            UUID authorizationId,
            UUID organizationId,
            UUID branchId,
            UUID studentProfileId,
            UUID parentUserId);

    @Modifying
    @Query("UPDATE AuthorizedCollector c SET c.isActive = false WHERE c.authorization.id = :authorizationId AND c.isActive = true")
    int deactivateForAuthorization(@Param("authorizationId") UUID authorizationId);
    java.util.Optional<AuthorizedCollector> findByIdAndOrganizationIdAndBranchIdAndStudentProfileIdAndAuthorizationIdAndParentUserIdAndIsActiveTrue(
            UUID id,
            UUID organizationId,
            UUID branchId,
            UUID studentProfileId,
            UUID authorizationId,
            UUID parentUserId);
}
