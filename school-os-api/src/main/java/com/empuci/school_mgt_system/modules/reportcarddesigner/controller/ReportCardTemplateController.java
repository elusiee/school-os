package com.empuci.school_mgt_system.modules.reportcarddesigner.controller;

import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.service.ReportCardTemplateService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/report-card/templates")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(
        code = "report_card_generation", displayName = "report card generation")
public class ReportCardTemplateController {
    private final ReportCardTemplateService service;
    private final SecurityContextHelper security;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_TEMPLATE_VIEW') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public List<RcDtos.TemplateSummary> list() {
        return service.list(org());
    }

    @GetMapping("/{templateId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_TEMPLATE_VIEW') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public RcDtos.TemplateDetail get(@PathVariable UUID templateId) {
        return service.get(org(), templateId);
    }

    @GetMapping("/{templateId}/config")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_TEMPLATE_VIEW') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public Map<String, Object> config(@PathVariable UUID templateId,
                                      @RequestParam(required = false) Integer version) {
        return service.config(org(), templateId, version);
    }

    @GetMapping("/{templateId}/versions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_CARD_TEMPLATE_VIEW') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_VIEW')")
    public List<RcDtos.VersionSummary> versions(@PathVariable UUID templateId) {
        return service.versions(org(), templateId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_CREATE')")
    public RcDtos.TemplateDetail create(@Valid @RequestBody RcDtos.TemplateCreate request) {
        return service.create(org(), user(), request);
    }

    @PostMapping("/{templateId}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_CREATE')")
    public RcDtos.TemplateDetail duplicate(@PathVariable UUID templateId, @RequestBody(required = false) Map<String, Object> body) {
        Object raw = body == null ? null : body.get("name");
        String name = raw == null ? "Copy of template" : String.valueOf(raw);
        return service.duplicate(org(), user(), templateId, name);
    }

    @PutMapping("/{templateId}/config")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_UPDATE')")
    public RcDtos.TemplateDetail updateConfig(@PathVariable UUID templateId, @Valid @RequestBody RcDtos.ConfigUpdate request) {
        return service.updateConfig(org(), user(), templateId, request);
    }

    @PatchMapping("/{templateId}/name")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_UPDATE')")
    public RcDtos.TemplateDetail rename(@PathVariable UUID templateId, @RequestBody Map<String, Object> body) {
        return service.rename(org(), user(), templateId, String.valueOf(body.get("name")));
    }

    @PostMapping("/{templateId}/activate")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_ACTIVATE')")
    public RcDtos.TemplateDetail activate(@PathVariable UUID templateId) {
        return service.activate(org(), user(), templateId);
    }

    @PostMapping("/{templateId}/deactivate")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_ACTIVATE')")
    public RcDtos.TemplateDetail deactivate(@PathVariable UUID templateId) {
        return service.deactivate(org(), user(), templateId);
    }

    private UUID org() { return TenantContext.getOrganizationId(); }
    private UUID user() { return security.getAuthenticatedUserId(); }
}
