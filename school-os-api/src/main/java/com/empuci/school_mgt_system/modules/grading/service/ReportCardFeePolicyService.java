package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.dto.request.ReportCardFeePolicyUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardFeePolicyResponse;
import com.empuci.school_mgt_system.modules.grading.entity.ReportCardFeeAccessPolicy;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardFeeAccessPolicyRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/** Manages school-scoped fee-clearance rules governing parent report-card access. */
@Service
@RequiredArgsConstructor
public class ReportCardFeePolicyService {

    private final ReportCardFeeAccessPolicyRepository repository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public ReportCardFeePolicyResponse getPolicy(UUID organizationId) {
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Organization context is required.");
        }
        return repository.findByOrganizationId(organizationId)
                .map(policy -> new ReportCardFeePolicyResponse(
                        policy.getOrganizationId(),
                        policy.isAllowPartPaymentAccess(),
                        policy.isAllowOwingSchoolFees(),
                        policy.isAllowOwingOtherFees(),
                        true,
                        policy.getUpdatedAt()))
                // Backward-compatible default: existing schools preserve full parent access until restricted.
                .orElseGet(() -> new ReportCardFeePolicyResponse(
                        organizationId,
                        true,
                        true,
                        true,
                        false,
                        null));
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public ReportCardFeePolicyResponse updatePolicy(
            UUID organizationId,
            UUID actorUserId,
            ReportCardFeePolicyUpdateRequest request) {
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Organization context is required.");
        }
        ReportCardFeeAccessPolicy policy = repository.findByOrganizationId(organizationId)
                .orElseGet(() -> ReportCardFeeAccessPolicy.builder()
                        .organizationId(organizationId)
                        .build());

        policy.setAllowPartPaymentAccess(Boolean.TRUE.equals(request.allowPartPaymentAccess()));
        policy.setAllowOwingSchoolFees(Boolean.TRUE.equals(request.allowOwingSchoolFees()));
        policy.setAllowOwingOtherFees(Boolean.TRUE.equals(request.allowOwingOtherFees()));
        policy.setUpdatedBy(actorUserId);

        ReportCardFeeAccessPolicy saved = repository.save(policy);
        User actor = actorUserId == null ? null
                : userRepository.findByOrganizationIdAndId(organizationId, actorUserId).orElse(null);
        auditService.record(
                actor,
                "UPDATE",
                "REPORT_CARD_ACCESS_POLICY",
                saved.getId(),
                String.format("allowPartPaymentAccess=%s, allowOwingSchoolFees=%s, allowOwingOtherFees=%s",
                        saved.isAllowPartPaymentAccess(),
                        saved.isAllowOwingSchoolFees(),
                        saved.isAllowOwingOtherFees()));

        return new ReportCardFeePolicyResponse(
                saved.getOrganizationId(),
                saved.isAllowPartPaymentAccess(),
                saved.isAllowOwingSchoolFees(),
                saved.isAllowOwingOtherFees(),
                true,
                saved.getUpdatedAt());
    }
}
