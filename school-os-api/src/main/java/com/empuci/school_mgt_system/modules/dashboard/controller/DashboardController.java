package com.empuci.school_mgt_system.modules.dashboard.controller;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.dashboard.dto.DashboardSummaryResponse;
import com.empuci.school_mgt_system.modules.dashboard.dto.OrganizationDashboardResponse;
import com.empuci.school_mgt_system.modules.dashboard.service.OrganizationDashboardService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final UserRepository userRepository;
    private final StudentProfileRepository studentRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContextHelper;
    private final OrganizationDashboardService organizationDashboardService;

    @GetMapping("/summary")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'DASHBOARD_VIEW')")
    public ResponseEntity<DashboardSummaryResponse> summary() {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();

        /*
         * DASHBOARD_VIEW only opens the page. The student figure must respect the
         * caller's actual STUDENT_VIEW resource scope, otherwise a teacher limited
         * to one class section sees the whole branch's student count.
         */
        ResourceAccess studentAccess = authorizationService.getAccessibleResourceIds(
                userId, orgId, branchId, "STUDENT_VIEW", ResourceType.CLASS_SECTION);
        long students;
        if (studentAccess.unrestricted()) {
            students = branchId == null
                    ? studentRepository.countByOrganizationId(orgId)
                    : studentRepository.countByOrganizationIdAndBranchId(orgId, branchId);
        } else if (studentAccess.resourceIds().isEmpty()) {
            students = 0;
        } else {
            students = studentRepository.countByCurrentClassSectionIdIn(studentAccess.resourceIds());
        }

        long users = branchId == null ? userRepository.countByOrganizationId(orgId)
                : userRepository.countVisibleInBranch(orgId, branchId);
        return ResponseEntity.ok(new DashboardSummaryResponse(orgId, branchId, users, students));
    }

    /** Organization-wide overview. Requires an explicitly granted, organization-scoped permission. */
    @GetMapping("/organization-overview")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ORGANIZATION_DASHBOARD_VIEW')")
    public ResponseEntity<OrganizationDashboardResponse> organizationOverview() {
        return ResponseEntity.ok(organizationDashboardService.overview());
    }
}
