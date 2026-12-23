package com.empuci.school_mgt_system.modules.academic.curriculum.controller;

import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.ParentCurriculumResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.service.ParentCurriculumSchemeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/parent-portal/curriculum/schemes")
@RequiredArgsConstructor
public class ParentCurriculumSchemeController {

    private final ParentCurriculumSchemeService parentCurriculumSchemeService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PARENT_PORTAL_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(
            code = "parent_portal", displayName = "parent portal")
    public ParentCurriculumResponse getPublishedSchemes(
            @RequestParam UUID studentId) {
        return parentCurriculumSchemeService.getPublishedSchemes(studentId);
    }
}
