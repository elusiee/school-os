package com.empuci.school_mgt_system.modules.grading.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.modules.finance.dto.response.StudentFeeClearanceResponse;
import com.empuci.school_mgt_system.modules.grading.dto.request.ResultGenerateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.ResultOverrideRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.ResultStatusUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardResponse;
import com.empuci.school_mgt_system.modules.grading.dto.response.TermResultResponse;
import com.empuci.school_mgt_system.modules.grading.service.ReportCardService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/report-card")
@RequiredArgsConstructor
@Slf4j
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "report_card_generation", displayName = "report card generation")
public class ReportCardController {

    private final ReportCardService reportCardService;

    @PostMapping("/results/generate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'RESULT_GENERATE')")
    public ResponseEntity<Map<String, String>> generateTermResults(@Valid @RequestBody ResultGenerateRequest request) {
        reportCardService.aggregateClassResults(request);
        return ResponseEntity.ok(Map.of("message", "Batch report card processing and ranking compilation completed successfully."));
    }

    @GetMapping("/results/student/{studentId}/term/{termId}/access")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId) || @authorizationEvaluator.canAccessStudentData(#studentId)")
    public ResponseEntity<StudentFeeClearanceResponse> getStudentReportCardAccess(
            @PathVariable UUID studentId,
            @PathVariable UUID termId) {
        return ResponseEntity.ok(reportCardService.checkParentReportCardAccess(studentId, termId));
    }

    @GetMapping("/results/student/{studentId}/term/{termId}")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId) || @authorizationEvaluator.canAccessStudentData(#studentId)")
    public ResponseEntity<ReportCardResponse> getStudentReportCard(
            @PathVariable UUID studentId,
            @PathVariable UUID termId) {
        ReportCardResponse res = reportCardService.loadReportCard(studentId, termId);
        log.debug("Loaded report card for student {} and term {}", studentId, termId);
        return ResponseEntity.ok(res);
    }

    @GetMapping("/results/staff/student/{studentId}/term/{termId}")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId)")
    public ResponseEntity<ReportCardResponse> getStaffReportCard(
            @PathVariable UUID studentId, @PathVariable UUID termId) {
        ReportCardResponse res = reportCardService.loadStaffReportCard(studentId, termId);
        log.debug("Loaded staff report card for student {} and term {}", studentId, termId);
        return ResponseEntity.ok(res);
    }

    @PatchMapping("/results/{resultId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'RESULT_PUBLISH') || @authorizationEvaluator.hasPermission(authentication, 'RESULT_UPDATE')")
    public ResponseEntity<TermResultResponse> updateResultStatus(
            @PathVariable UUID resultId,
            @Valid @RequestBody ResultStatusUpdateRequest request) {
        return ResponseEntity.ok(reportCardService.updateResultStatus(resultId, request));
    }

    @PatchMapping("/results/{resultId}/override")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'RESULT_OVERRIDE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "result_finalization", displayName = "result finalization")
    public ResponseEntity<TermResultResponse> adminHistoricalOverride(
            @PathVariable UUID resultId,
            @Valid @RequestBody ResultOverrideRequest request) {

        // Safely extract out the active administrator userId from the authenticated security thread context
        AuthenticatedUser principal = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        UUID currentAdminUserId = principal.userId();

        return ResponseEntity.ok(reportCardService.overrideTermResult(resultId, request, currentAdminUserId));
    }

    // Finalizes all generated draft results for the selected term in the caller's authorized branch scope.
    @PostMapping("/results/finalize")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'RESULT_PUBLISH')")
    public ResponseEntity<Void> finalizeTermResults(@Valid @RequestBody UUID termId) {
        reportCardService.finalizeReportCard(termId);
        return ResponseEntity.noContent().build();
    }

}
