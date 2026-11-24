package com.empuci.school_mgt_system.modules.forms.repository;

import com.empuci.school_mgt_system.modules.forms.entity.CustomFormSubmission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CustomFormSubmissionRepository extends JpaRepository<CustomFormSubmission, UUID> {

    Optional<CustomFormSubmission> findByIdAndOrganizationIdAndFormId(UUID id, UUID organizationId, UUID formId);

    Page<CustomFormSubmission> findByOrganizationIdAndFormIdOrderByCreatedAtDesc(
            UUID organizationId, UUID formId, Pageable pageable);

    Page<CustomFormSubmission> findByOrganizationIdAndFormIdAndBranchIdOrderByCreatedAtDesc(
            UUID organizationId, UUID formId, UUID branchId, Pageable pageable);

    Page<CustomFormSubmission> findByOrganizationIdAndFormIdOrderByCreatedAtAsc(
            UUID organizationId, UUID formId, Pageable pageable);

    Page<CustomFormSubmission> findByOrganizationIdAndFormIdAndBranchIdOrderByCreatedAtAsc(
            UUID organizationId, UUID formId, UUID branchId, Pageable pageable);

    boolean existsByOrganizationIdAndFormIdAndSubmittedBy(UUID organizationId, UUID formId, UUID submittedBy);
}
