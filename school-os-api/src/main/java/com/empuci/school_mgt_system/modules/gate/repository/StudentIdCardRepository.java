package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.StudentIdCard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface StudentIdCardRepository extends JpaRepository<StudentIdCard, UUID> {
    Optional<StudentIdCard> findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
            UUID organizationId, UUID branchId, UUID studentProfileId);

    Optional<StudentIdCard> findByOrganizationIdAndBranchIdAndTokenHashAndRevokedAtIsNull(
            UUID organizationId, UUID branchId, String tokenHash);

    long countByOrganizationIdAndBranchIdAndStudentProfileId(UUID organizationId, UUID branchId, UUID studentProfileId);
}
