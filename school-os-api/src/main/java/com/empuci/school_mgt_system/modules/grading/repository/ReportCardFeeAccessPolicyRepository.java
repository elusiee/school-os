package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.modules.grading.entity.ReportCardFeeAccessPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ReportCardFeeAccessPolicyRepository extends JpaRepository<ReportCardFeeAccessPolicy, UUID> {
    Optional<ReportCardFeeAccessPolicy> findByOrganizationId(UUID organizationId);
}
