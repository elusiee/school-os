package com.empuci.school_mgt_system.modules.grading.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.grading.dto.request.GradeScaleRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.GradeScaleResponse;
import com.empuci.school_mgt_system.modules.grading.entity.GradeScale;
import com.empuci.school_mgt_system.modules.grading.service.GradeScaleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/grade-scales")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "grading", displayName = "grading")
public class GradeScaleController {

    private final GradeScaleService gradeScaleService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(
            "@authorizationEvaluator.hasOrganizationPermission(authentication, 'GRADE_SCALE_MANAGE')"
    )
    public GradeScaleResponse create(
            @Valid @RequestBody GradeScaleRequest request
    ) {
        return gradeScaleService.create(request);
    }

    @GetMapping
    @PreAuthorize(
            "@authorizationEvaluator.hasPermission(authentication, 'GRADE_SCALE_VIEW')"
    )
    public List<GradeScaleResponse> findAll() {
        return gradeScaleService.findAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize(
            "@authorizationEvaluator.hasPermission(authentication, 'GRADE_SCALE_VIEW')"
    )
    public GradeScaleResponse findById(@PathVariable UUID id) {
        return gradeScaleService.findById(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize(
            "@authorizationEvaluator.hasOrganizationPermission(authentication, 'GRADE_SCALE_MANAGE')"
    )
    public GradeScaleResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody GradeScaleRequest request
    ) {
        return gradeScaleService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(
            "@authorizationEvaluator.hasOrganizationPermission(authentication, 'GRADE_SCALE_MANAGE')"
    )
    public void delete(@PathVariable UUID id) {
        gradeScaleService.delete(id);
    }
}
