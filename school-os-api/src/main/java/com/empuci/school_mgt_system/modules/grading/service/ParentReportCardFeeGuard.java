package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.finance.service.StudentFeeClearanceService;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Enforces school fee-clearance rules on parent-accessible report-card sub-resources
 * (trait ratings, custom sections) so parents cannot read restricted report-card data
 * outside the main report-card endpoints.
 */
@Component
@RequiredArgsConstructor
public class ParentReportCardFeeGuard {

    private final StudentFeeClearanceService feeClearanceService;
    private final StudentProfileRepository studentRepository;
    private final TermRepository termRepository;
    private final TermResultRepository termResultRepository;
    private final ParentStudentMappingRepository parentMappingRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public void assertParentAllowedForStudentAndTerm(UUID studentId, UUID termId) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID orgId = TenantContext.getOrganizationId();
        if (userId == null || orgId == null || studentId == null || termId == null) {
            return;
        }

        boolean portalAuthority = securityHelper.hasAuthority("PARENT_PORTAL_VIEW")
                || securityHelper.hasAuthority("PARENT_VIEW");
        if (!portalAuthority) {
            return;
        }

        boolean linkedParent = parentMappingRepository
                .findByParentStudentAndOrganization(userId, studentId, orgId)
                .isPresent();
        if (!linkedParent) {
            return;
        }

        StudentProfile student = studentRepository.findById(studentId)
                .filter(candidate -> candidate.getOrganization() != null
                        && Objects.equals(orgId, candidate.getOrganization().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found."));

        // Authorized school staff retain access according to their staff permissions/scope.
        if (hasStaffReportCardAccess(userId, orgId, student, termId)) {
            return;
        }

        Term term = termRepository.findByIdAndOrganizationId(termId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Term not found."));

        feeClearanceService.assertParentCanViewReportCard(student, term);
    }

    private boolean hasStaffReportCardAccess(UUID userId, UUID orgId, StudentProfile student, UUID termId) {
        UUID branchId = BranchContext.getBranchId();
        UUID studentBranch = student.getBranch() != null ? student.getBranch().getId() : null;
        if (branchId != null && !Objects.equals(branchId, studentBranch)) {
            return false;
        }

        UUID sectionId = student.getCurrentClassSection() != null ? student.getCurrentClassSection().getId() : null;
        TermResult result = termResultRepository.findByStudentProfileIdAndTermId(student.getId(), termId).orElse(null);

        for (String perm : Set.of("RESULT_VIEW", "REPORT_CARD_CUSTOM_DATA_ENTRY")) {
            if (authorizationService.hasResourceAccess(
                    userId, orgId, branchId, perm, ResourceType.STUDENT, student.getId())) {
                return true;
            }
            if (sectionId != null && authorizationService.hasAssignmentResourceAccess(
                    userId, orgId, branchId, perm, ResourceType.CLASS_SECTION, sectionId)) {
                return true;
            }
            if (result != null && result.getClassSection() != null
                    && authorizationService.hasAssignmentResourceAccess(
                    userId, orgId, branchId, perm, ResourceType.CLASS_SECTION, result.getClassSection().getId())) {
                return true;
            }
            if (result != null && authorizationService.hasAssignmentResourceAccess(
                    userId, orgId, branchId, perm, ResourceType.RESULT, result.getId())) {
                return true;
            }
        }
        return false;
    }
}
