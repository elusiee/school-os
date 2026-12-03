package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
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
    private final AuthorizationService authorization;
    private final SecurityContextHelper security;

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
        UUID branchId = BranchContext.getBranchId();
        boolean allowed = authorization.hasOrganizationScope(userId, organizationId)
                || authorization.hasResourceAccess(userId, organizationId, branchId, permission,
                        ResourceType.STUDENT, studentId)
                || (student.getBranch() != null && authorization.hasResourceAccess(userId, organizationId,
                        student.getBranch().getId(), permission, ResourceType.STUDENT, studentId));
        if (!allowed) throw new AccessDeniedException("You cannot enter report information for this student.");
    }
}
