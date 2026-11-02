// AcademicSessionRepository.java
package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AcademicSessionRepository extends JpaRepository<AcademicSession, UUID> {
    List<AcademicSession> findByOrganizationId(UUID organizationId);
    List<AcademicSession> findByOrganizationIdAndIsArchivedFalse(UUID organizationId);
    Optional<AcademicSession> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<AcademicSession> findByOrganizationIdAndIsCurrentTrue(
            UUID organizationId
    );

    @Modifying
    @Query("UPDATE AcademicSession a SET a.isCurrent = false WHERE a.organization.id = :orgId")
    void resetCurrentSessionForOrg(UUID orgId);
}
