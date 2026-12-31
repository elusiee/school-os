package com.empuci.school_mgt_system.modules.academic.curriculum.controller;

import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumProgressUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumProgressHistoryResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumProgressResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumTeachingSectionResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.service.CurriculumProgressService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/curriculum/schemes/{schemeId}")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.CURRICULUM, displayName = "curriculum and scheme of work")
public class CurriculumProgressController {

    private final CurriculumProgressService progressService;

    @GetMapping("/sections")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHEME_OF_WORK_VIEW')")
    public List<CurriculumTeachingSectionResponse> getTeachingSections(@PathVariable UUID schemeId) {
        return progressService.getTeachingSections(schemeId);
    }

    @GetMapping("/sections/{sectionId}/progress")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHEME_OF_WORK_VIEW')")
    public List<CurriculumProgressResponse> getProgress(
            @PathVariable UUID schemeId, @PathVariable UUID sectionId) {
        return progressService.getProgress(schemeId, sectionId);
    }

    @PutMapping("/sections/{sectionId}/items/{itemId}/progress")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CURRICULUM_PROGRESS_UPDATE')")
    public CurriculumProgressResponse updateProgress(
            @PathVariable UUID schemeId,
            @PathVariable UUID sectionId,
            @PathVariable UUID itemId,
            @Valid @RequestBody CurriculumProgressUpdateRequest request) {
        return progressService.updateProgress(schemeId, sectionId, itemId, request);
    }

    @GetMapping("/sections/{sectionId}/items/{itemId}/history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CURRICULUM_PROGRESS_HISTORY_VIEW')")
    public List<CurriculumProgressHistoryResponse> getHistory(
            @PathVariable UUID schemeId, @PathVariable UUID sectionId, @PathVariable UUID itemId) {
        return progressService.getHistory(schemeId, sectionId, itemId);
    }
}
