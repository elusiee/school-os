package com.empuci.school_mgt_system.modules.reportcarddesigner.controller;

import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.service.ReportCardRenderService;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Single authoritative render-data endpoint used by the designer preview and the PDF renderer. */
@RestController
@RequestMapping("/report-card/render")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(
        code = "report_card_generation", displayName = "report card generation")
public class ReportCardRenderController {
    private final ReportCardRenderService service;

    @GetMapping("/students/{studentId}/terms/{termId}")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId) || @authorizationEvaluator.canAccessStudentData(#studentId)")
    public RcDtos.RenderData render(@PathVariable UUID studentId, @PathVariable UUID termId) {
        return service.render(TenantContext.getOrganizationId(), studentId, termId);
    }
}
