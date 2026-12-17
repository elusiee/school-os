package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/** Tenant/branch/resource guard for student-specific report data entry. */
@Component
@RequiredArgsConstructor
public class ReportCardDataEntryGuard {
    private final StudentProfileRepository students;
    private final TermRepository terms;
    private final TermResultRepository results;
    private final AuthorizationService authorization;
    private final SecurityContextHelper security;

    public boolean hasAccess(UUID studentId, UUID termId, String permission) {
        UUID userId = security.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        if (userId == null || organizationId == null || studentId == null || termId == null
                || permission == null) {
            return false;
        }

        StudentProfile student = students.findByIdInActiveBranch(studentId)
                .filter(s -> s.getOrganization() != null
                        && organizationId.equals(s.getOrganization().getId()))
                .orElse(null);
        if (student == null || terms.findByIdAndOrganizationId(termId, organizationId).isEmpty()) {
            return false;
        }
        return hasPermissionForStudent(userId, organizationId, student, termId, permission);
    }

    public void requireTerm(UUID organizationId, UUID termId) {
        if (termId == null || terms.findByIdAndOrganizationId(termId, organizationId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Term not found.");
        }
    }

    public void require(UUID organizationId, UUID studentId, UUID termId, String permission) {
        UUID userId = security.getAuthenticatedUserId();
        if (userId == null) throw new AccessDeniedException("Authentication is required.");
        StudentProfile student = students.findByIdInActiveBranch(studentId)
                .filter(s -> s.getOrganization() != null && organizationId.equals(s.getOrganization().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found in the active branch."));
        if (termId == null || terms.findByIdAndOrganizationId(termId, organizationId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Term not found.");
        }
        if (!hasPermissionForStudent(userId, organizationId, student, termId, permission)) {
            throw new AccessDeniedException("You cannot enter report information for this student.");
        }
    }

    public void requireOrganizationWidePermission(UUID organizationId, UUID termId, String... permissions) {
        UUID userId = security.getAuthenticatedUserId();
        if (userId == null) throw new AccessDeniedException("Authentication is required.");
        requireTerm(organizationId, termId);
        boolean allowed = java.util.Arrays.stream(permissions)
                .anyMatch(permission -> authorization.hasUnrestrictedOrganizationPermission(
                        userId, organizationId, permission));
        if (!allowed) {
            throw new AccessDeniedException("This report-card operation requires unrestricted organization access.");
        }
    }

    private boolean hasPermissionForStudent(UUID userId, UUID organizationId, StudentProfile student,
                                            UUID termId, String permission) {
        UUID branchId = BranchContext.getBranchId();
        UUID studentId = student.getId();
        if (authorization.hasAssignmentResourceAccess(userId, organizationId, branchId,
                permission, ResourceType.STUDENT, studentId)) {
            return true;
        }

        TermResult result = results.findByStudentProfileIdAndTermId(studentId, termId).orElse(null);
        if (result != null) {
            if (result.getClassSection() == null) {
                return false;
            }
            UUID resultSectionId = result.getClassSection().getId();
            return authorization.hasResourceAccess(userId, organizationId, branchId,
                    permission, ResourceType.CLASS_SECTION, resultSectionId)
                    || authorization.hasAssignmentResourceAccess(userId, organizationId, branchId,
                    permission, ResourceType.RESULT, result.getId());
        }

        ClassSection currentSection = student.getCurrentClassSection();
        return currentSection != null && authorization.hasResourceAccess(
                userId, organizationId, branchId, permission, ResourceType.CLASS_SECTION, currentSection.getId());
    }
}
