package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.modules.grading.entity.ReportCardUserSignature;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ReportCardUserSignatureRepository extends JpaRepository<ReportCardUserSignature, UUID> {
    Optional<ReportCardUserSignature> findByUserIdAndOrganizationId(UUID userId, UUID organizationId);
}
