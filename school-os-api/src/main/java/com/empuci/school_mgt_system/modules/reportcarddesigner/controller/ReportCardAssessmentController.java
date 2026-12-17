package com.empuci.school_mgt_system.modules.reportcarddesigner.controller;

import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.service.ReportCardAssessmentService;
import com.empuci.school_mgt_system.modules.grading.service.ParentReportCardFeeGuard;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/report-card/assessments")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(
        code = "report_card_generation", displayName = "report card generation")
public class ReportCardAssessmentController {
    private final ReportCardAssessmentService service;
    private final SecurityContextHelper security;
    private final ParentReportCardFeeGuard feeGuard;

    @GetMapping("/categories")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public List<RcDtos.TraitCategory> categories() {
        return service.categories(org());
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE')")
    public RcDtos.TraitCategory createCategory(@Valid @RequestBody RcDtos.CategoryRequest request) {
        return service.createCategory(org(), user(), request);
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE')")
    public RcDtos.TraitCategory updateCategory(@PathVariable UUID id, @Valid @RequestBody RcDtos.CategoryRequest request) {
        return service.updateCategory(org(), user(), id, request);
    }

    @DeleteMapping("/categories/{id}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE')")
    public void deleteCategory(@PathVariable UUID id) {
        service.deleteCategory(org(), user(), id);
    }

    @PostMapping("/categories/{categoryId}/traits")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE')")
    public RcDtos.Trait createTrait(@PathVariable UUID categoryId, @Valid @RequestBody RcDtos.TraitRequest request) {
        return service.createTrait(org(), user(), categoryId, request);
    }

    @PutMapping("/traits/{id}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE')")
    public RcDtos.Trait updateTrait(@PathVariable UUID id, @Valid @RequestBody RcDtos.TraitRequest request) {
        return service.updateTrait(org(), user(), id, request);
    }

    @GetMapping("/traits")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public List<RcDtos.Trait> traits() {
        return service.traits(org());
    }

    @GetMapping("/scales")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public List<RcDtos.RatingScale> scales() {
        return service.scales(org());
    }

    @PostMapping("/scales")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE')")
    public RcDtos.RatingScale saveScale(@Valid @RequestBody RcDtos.ScaleRequest request) {
        return service.saveScale(org(), user(), request);
    }

    @PostMapping("/scales/{id}/active")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_ASSESSMENT_MANAGE')")
    public RcDtos.RatingScale setScaleActive(@PathVariable UUID id, @RequestParam boolean active) {
        return service.setScaleActive(org(), user(), id, active);
    }

    @GetMapping("/students/{studentId}/terms/{termId}/scores")
    @PreAuthorize("@reportCardDataEntryGuard.hasAccess(#studentId, #termId, 'REPORT_CARD_CUSTOM_DATA_ENTRY') || @reportCardDataEntryGuard.hasAccess(#studentId, #termId, 'RESULT_VIEW') || @authorizationEvaluator.canAccessStudentData(#studentId)")
    public List<RcDtos.TraitScore> scores(@PathVariable UUID studentId, @PathVariable UUID termId) {
        feeGuard.assertParentAllowedForStudentAndTerm(studentId, termId);
        return service.scores(org(), studentId, termId);
    }

    @PutMapping("/students/{studentId}/terms/{termId}/scores")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_CUSTOM_DATA_ENTRY')")
    public List<RcDtos.TraitScore> saveScores(@PathVariable UUID studentId, @PathVariable UUID termId,
                                              @Valid @RequestBody RcDtos.TraitScoresRequest request) {
        return service.saveScores(org(), user(), studentId, termId, request);
    }

    private UUID org() { return TenantContext.getOrganizationId(); }
    private UUID user() { return security.getAuthenticatedUserId(); }
}
