package com.empuci.school_mgt_system.modules.dashboard.controller;

import com.empuci.school_mgt_system.modules.dashboard.dto.DashboardSummaryResponse;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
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

    @GetMapping("/summary")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'DASHBOARD_VIEW')")
    public ResponseEntity<DashboardSummaryResponse> summary() {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        long students = branchId == null
                ? studentRepository.countByOrganizationId(orgId)
                : studentRepository.countByOrganizationIdAndBranchId(orgId, branchId);
        long users = branchId == null ? userRepository.countByOrganizationId(orgId)
                : userRepository.countVisibleInBranch(orgId, branchId);
        return ResponseEntity.ok(new DashboardSummaryResponse(orgId, branchId, users, students));
    }
}
