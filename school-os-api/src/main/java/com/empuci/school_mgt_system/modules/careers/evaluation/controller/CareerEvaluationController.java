package com.empuci.school_mgt_system.modules.careers.evaluation.controller;

import com.empuci.school_mgt_system.modules.careers.evaluation.dto.*;
import com.empuci.school_mgt_system.modules.careers.evaluation.service.CareerEvaluationService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.RECRUITMENT, displayName = "recruitment and careers")
public class CareerEvaluationController {

    private final CareerEvaluationService service;

    @GetMapping("/careers/recruitment/evaluation-templates")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'CAREER_EVALUATION_TEMPLATE_MANAGE')")
    public ResponseEntity<List<EvaluationTemplateResponse>> listTemplates() {
        return ResponseEntity.ok(service.listTemplates());
    }

    @PostMapping("/careers/recruitment/evaluation-templates")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'CAREER_EVALUATION_TEMPLATE_MANAGE')")
    public ResponseEntity<EvaluationTemplateResponse> createTemplate(@Valid @RequestBody EvaluationTemplateCreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createTemplate(req));
    }

    @PostMapping("/careers/recruitment/evaluation-templates/{templateId}/versions")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'CAREER_EVALUATION_TEMPLATE_MANAGE')")
    public ResponseEntity<EvaluationTemplateVersionResponse> createVersion(@PathVariable UUID templateId, @Valid @RequestBody EvaluationTemplateVersionCreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createVersion(templateId, req));
    }

    @PostMapping("/careers/recruitment/interviews/{interviewId}/evaluation-assignment")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_EVALUATION_TEMPLATE_MANAGE')")
    public ResponseEntity<Void> assignTemplate(@PathVariable UUID interviewId, @Valid @RequestBody EvaluationAssignmentRequest req) {
        service.assignTemplateVersionToInterview(interviewId, req);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/careers/recruitment/interviews/{interviewId}/evaluations")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_EVALUATION_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'CAREER_EVALUATION_SUBMIT')")
    public ResponseEntity<EvaluationSummaryResponse> summary(@PathVariable UUID interviewId) {
        return ResponseEntity.ok(service.getEvaluationSummary(interviewId));
    }

    @PutMapping("/careers/recruitment/interviews/{interviewId}/evaluations/me")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_EVALUATION_SUBMIT')")
    public ResponseEntity<EvaluationResponse> saveDraft(@PathVariable UUID interviewId, @Valid @RequestBody EvaluationDraftSaveRequest req) {
        return ResponseEntity.ok(service.saveDraft(interviewId, req));
    }

    @PostMapping("/careers/recruitment/interviews/{interviewId}/evaluations/me/submit")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_EVALUATION_SUBMIT')")
    public ResponseEntity<EvaluationResponse> submit(@PathVariable UUID interviewId, @Valid @RequestBody EvaluationSubmitRequest req) {
        return ResponseEntity.ok(service.submit(interviewId, req));
    }
}
