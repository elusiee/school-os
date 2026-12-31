package com.empuci.school_mgt_system.modules.academic.curriculum.controller;

import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumSchemeDraftRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumSchemeRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumSchemeResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.service.CurriculumSchemeService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/curriculum/schemes")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.CURRICULUM, displayName = "curriculum and scheme of work")
public class CurriculumSchemeController {

    private final CurriculumSchemeService curriculumSchemeService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHEME_OF_WORK_VIEW')")
    public List<CurriculumSchemeResponse> list(
            @RequestParam(required = false) UUID sessionId,
            @RequestParam(required = false) UUID termId,
            @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) UUID subjectId,
            @RequestParam(defaultValue = "false") boolean publishedOnly) {
        return curriculumSchemeService.list(sessionId, termId, classId, subjectId, publishedOnly);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHEME_OF_WORK_MANAGE')")
    public CurriculumSchemeResponse create(@Valid @RequestBody CurriculumSchemeRequest request) {
        return curriculumSchemeService.create(request);
    }

    @GetMapping("/{schemeId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHEME_OF_WORK_VIEW')")
    public CurriculumSchemeResponse get(@PathVariable UUID schemeId) {
        return curriculumSchemeService.get(schemeId);
    }

    @PutMapping("/{schemeId}/draft")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHEME_OF_WORK_MANAGE')")
    public CurriculumSchemeResponse updateDraft(
            @PathVariable UUID schemeId,
            @Valid @RequestBody CurriculumSchemeDraftRequest request) {
        return curriculumSchemeService.updateDraft(schemeId, request);
    }

    @PostMapping("/{schemeId}/revisions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHEME_OF_WORK_MANAGE')")
    public CurriculumSchemeResponse startRevision(@PathVariable UUID schemeId) {
        return curriculumSchemeService.startRevision(schemeId);
    }

    @PostMapping("/{schemeId}/publish")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHEME_OF_WORK_PUBLISH')")
    public CurriculumSchemeResponse publish(@PathVariable UUID schemeId) {
        return curriculumSchemeService.publish(schemeId);
    }

    @PostMapping("/{schemeId}/archive")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHEME_OF_WORK_MANAGE')")
    public void archive(@PathVariable UUID schemeId) {
        curriculumSchemeService.archive(schemeId);
    }
}
