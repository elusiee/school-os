package com.empuci.school_mgt_system.modules.grading.controller;

import com.empuci.school_mgt_system.modules.grading.dto.request.ReportCardFeePolicyUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardFeePolicyResponse;
import com.empuci.school_mgt_system.modules.grading.service.ReportCardFeePolicyService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresActiveSubscription;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** School-level configuration for fee-based parent report-card access. */
@RestController
@RequestMapping("/report-card/access-policy")
@RequiredArgsConstructor
@RequiresActiveSubscription(displayName = "report card access policy")
@RequiresEntitlement(code = PlanEntitlementService.REPORT_CARD_GENERATION, displayName = "report card generation")
public class ReportCardFeePolicyController {

    private final ReportCardFeePolicyService policyService;
    private final SecurityContextHelper securityContext;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasSchoolOwnerRole(authentication) || @authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_VIEW')")
    public ResponseEntity<ReportCardFeePolicyResponse> getPolicy() {
        return ResponseEntity.ok(policyService.getPolicy(TenantContext.getOrganizationId()));
    }

    @PutMapping
    @PreAuthorize("@authorizationEvaluator.hasSchoolOwnerRole(authentication)")
    public ResponseEntity<ReportCardFeePolicyResponse> updatePolicy(
            @Valid @RequestBody ReportCardFeePolicyUpdateRequest request) {
        return ResponseEntity.ok(policyService.updatePolicy(
                TenantContext.getOrganizationId(),
                securityContext.getAuthenticatedUserId(),
                request));
    }
}
