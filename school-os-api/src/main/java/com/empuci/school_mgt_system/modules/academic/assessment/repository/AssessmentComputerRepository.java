package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentComputer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentComputerRepository extends JpaRepository<AssessmentComputer, UUID> {

    List<AssessmentComputer> findByOrganizationIdAndBranchIdAndVenueIdOrderByCodeAsc(
            UUID organizationId, UUID branchId, UUID venueId);

    Optional<AssessmentComputer> findByIdAndOrganizationIdAndBranchId(
            UUID id, UUID organizationId, UUID branchId);

    Optional<AssessmentComputer> findByEnrollmentCodeHashAndOrganizationId(
            String enrollmentCodeHash, UUID organizationId);

    Optional<AssessmentComputer> findByDeviceTokenHash(String deviceTokenHash);

    boolean existsByOrganizationIdAndBranchIdAndCodeIgnoreCase(
            UUID organizationId, UUID branchId, String code);

    long countByVenueId(UUID venueId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AssessmentComputer c where c.id = :id and c.organization.id = :organizationId")
    Optional<AssessmentComputer> findForUpdate(
            @Param("id") UUID id, @Param("organizationId") UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AssessmentComputer c where c.deviceTokenHash = :tokenHash")
    Optional<AssessmentComputer> findForUpdateByDeviceTokenHash(@Param("tokenHash") String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select c from AssessmentComputer c
        where c.enrollmentCodeHash = :codeHash and c.organization.id = :organizationId
        """)
    Optional<AssessmentComputer> findForEnrollment(
            @Param("codeHash") String codeHash, @Param("organizationId") UUID organizationId);
}
