package com.empuci.school_mgt_system.modules.reportcarddesigner.controller;

import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.service.ReportCardTemplateService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/report-card/assignments")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(
        code = "report_card_generation", displayName = "report card generation")
public class ReportCardAssignmentController {
    private final ReportCardTemplateService service;
    private final SecurityContextHelper security;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_VIEW') || @authorizationEvaluator.hasOrganizationPermission(authentication, 'RESULT_VIEW')")
    public List<RcDtos.Assignment> list() {
        return service.assignments(TenantContext.getOrganizationId());
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_ASSIGN')")
    public RcDtos.Assignment save(@Valid @RequestBody RcDtos.AssignmentRequest request) {
        return service.saveAssignment(TenantContext.getOrganizationId(), security.getAuthenticatedUserId(), request);
    }

    @DeleteMapping("/{assignmentId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_ASSIGN')")
    public void delete(@PathVariable UUID assignmentId) {
        service.deleteAssignment(TenantContext.getOrganizationId(), security.getAuthenticatedUserId(), assignmentId);
    }
}
