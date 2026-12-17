package com.empuci.school_mgt_system.modules.reportcarddesigner.controller;

import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.service.ReportCardCustomSectionService;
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
@RequestMapping("/report-card/custom-sections")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(
        code = "report_card_generation", displayName = "report card generation")
public class ReportCardCustomSectionController {
    private final ReportCardCustomSectionService service;
    private final SecurityContextHelper security;
    private final ParentReportCardFeeGuard feeGuard;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_TEMPLATE_VIEW') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public List<RcDtos.CustomSection> list() {
        return service.sections(org());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_TEMPLATE_VIEW') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public RcDtos.CustomSection get(@PathVariable UUID id) {
        return service.get(org(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_UPDATE')")
    public RcDtos.CustomSection create(@Valid @RequestBody RcDtos.CustomSectionRequest request) {
        return service.create(org(), user(), request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_UPDATE')")
    public RcDtos.CustomSection update(@PathVariable UUID id, @Valid @RequestBody RcDtos.CustomSectionRequest request) {
        return service.update(org(), user(), id, request);
    }

    @GetMapping("/students/{studentId}/terms/{termId}/values")
    @PreAuthorize("@reportCardDataEntryGuard.hasAccess(#studentId, #termId, 'REPORT_CARD_CUSTOM_DATA_ENTRY') || @reportCardDataEntryGuard.hasAccess(#studentId, #termId, 'RESULT_VIEW') || @authorizationEvaluator.canAccessStudentData(#studentId)")
    public List<RcDtos.CustomValue> studentValues(@PathVariable UUID studentId, @PathVariable UUID termId) {
        feeGuard.assertParentAllowedForStudentAndTerm(studentId, termId);
        return service.valuesForStudent(org(), studentId, termId);
    }

    @GetMapping("/terms/{termId}/values")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_TEMPLATE_VIEW') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public List<RcDtos.CustomValue> termValues(@PathVariable UUID termId) {
        return service.valuesForTerm(org(), termId);
    }

    @PutMapping("/{sectionId}/values")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_CUSTOM_DATA_ENTRY')")
    public RcDtos.CustomValue saveValue(@PathVariable UUID sectionId,
                                        @Valid @RequestBody RcDtos.CustomValueRequest request) {
        return service.saveValue(org(), user(), sectionId, request);
    }

    @PutMapping("/{sectionId}/static-values")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_UPDATE')")
    public RcDtos.CustomValue saveStaticValue(@PathVariable UUID sectionId,
                                              @Valid @RequestBody RcDtos.StaticValueRequest request) {
        return service.saveStaticValue(org(), user(), sectionId, request);
    }

    private UUID org() { return TenantContext.getOrganizationId(); }
    private UUID user() { return security.getAuthenticatedUserId(); }
}
