package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalAuthorization;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StudentDismissalAuthorizationRepository extends JpaRepository<StudentDismissalAuthorization, UUID> {
    Optional<StudentDismissalAuthorization> findByOrganizationIdAndBranchIdAndStudentProfileId(
            UUID organizationId, UUID branchId, UUID studentProfileId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select authorization
            from StudentDismissalAuthorization authorization
            where authorization.organization.id = :organizationId
              and authorization.branch.id = :branchId
              and authorization.studentProfile.id = :studentProfileId
            """)
    Optional<StudentDismissalAuthorization> lockByScope(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("studentProfileId") UUID studentProfileId);
}
