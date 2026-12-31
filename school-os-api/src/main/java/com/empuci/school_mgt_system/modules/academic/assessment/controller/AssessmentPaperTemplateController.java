package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperTemplateRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentPaperTemplateResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentPaperService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/assessment-paper-templates")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.CBT_ASSESSMENTS, displayName = "CBT and assessment devices")
public class AssessmentPaperTemplateController {

    private final AssessmentPaperService paperService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public List<AssessmentPaperTemplateResponse> list() {
        return paperService.templatesForOrganization();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ASSESSMENT_PAPER_TEMPLATE_MANAGE')")
    public AssessmentPaperTemplateResponse create(
            @Valid @RequestBody AssessmentPaperTemplateRequest request) {
        return paperService.createTemplate(request);
    }

    @PutMapping("/{templateId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ASSESSMENT_PAPER_TEMPLATE_MANAGE')")
    public AssessmentPaperTemplateResponse update(
            @PathVariable UUID templateId,
            @Valid @RequestBody AssessmentPaperTemplateRequest request) {
        return paperService.updateTemplate(templateId, request);
    }

    @DeleteMapping("/{templateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ASSESSMENT_PAPER_TEMPLATE_MANAGE')")
    public void archive(@PathVariable UUID templateId) {
        paperService.archiveTemplate(templateId);
    }
}
