package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentManualMarkRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptResetRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentModerationRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentResultCorrectionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptResultResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentMarkingWorkspaceResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentManualMarkResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptService;
import com.empuci.school_mgt_system.modules.grading.service.CbtScoreTransferService;
import com.empuci.school_mgt_system.modules.grading.dto.ScoreResponse;
import com.empuci.school_mgt_system.modules.grading.dto.CbtTransferStatusResponse;
import com.empuci.school_mgt_system.modules.grading.dto.CbtTransferReconciliationRequest;
import com.empuci.school_mgt_system.modules.grading.dto.CbtTransferStatusResponse;
import com.empuci.school_mgt_system.modules.grading.dto.CbtTransferReconciliationRequest;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/assessment-results")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.CBT_ASSESSMENTS, displayName = "CBT and assessment devices")
public class AssessmentResultController {

    private final AssessmentAttemptService attemptService;
    private final CbtScoreTransferService transferService;

    @GetMapping("/{attemptId}/marking")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MARK_SUBMIT') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MODERATE_RESULTS') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_APPROVE_RESULTS') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_PUBLISH_RESULTS') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CORRECT_RESULTS')")
    public ResponseEntity<AssessmentMarkingWorkspaceResponse> markingWorkspace(
            @PathVariable UUID attemptId) {
        return ResponseEntity.ok(attemptService.markingWorkspace(attemptId));
    }

    @PostMapping("/{attemptId}/marks")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MARK_SUBMIT')")
    public ResponseEntity<AssessmentManualMarkResponse> mark(
            @PathVariable UUID attemptId,
            @Valid @RequestBody AssessmentManualMarkRequest request) {
        var mark = attemptService.markManually(
                attemptId, request.questionNumber(), request.awardedMarks(), request.reason());
        return ResponseEntity.ok(new AssessmentManualMarkResponse(
                mark.getId(), mark.getQuestionNumber(), mark.getMarkingStatus(),
                mark.getAwardedMarks(), mark.getMaximumMarks(),
                mark.getReviewerId(), mark.getReviewedAt(), mark.getReviewReason()));
    }

    @PostMapping("/{attemptId}/submit-moderation")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MARK_SUBMIT')")
    public ResponseEntity<AssessmentAttemptResultResponse> submitModeration(
            @PathVariable UUID attemptId) {
        return ResponseEntity.ok(attemptService.submitForModeration(attemptId));
    }

    @PostMapping("/{attemptId}/return-moderation")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MODERATE_RESULTS')")
    public ResponseEntity<AssessmentAttemptResultResponse> returnModeration(
            @PathVariable UUID attemptId,
            @Valid @RequestBody AssessmentModerationRequest request) {
        return ResponseEntity.ok(attemptService.returnForCorrection(attemptId, request.reason()));
    }

    @PostMapping("/{attemptId}/reset")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_ATTEMPT_RESET')")
    public ResponseEntity<Void> reset(
            @PathVariable UUID attemptId,
            @Valid @RequestBody AssessmentAttemptResetRequest request) {
        attemptService.resetAttempt(attemptId, request.reason());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{attemptId}/approve")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_APPROVE_RESULTS')")
    public ResponseEntity<AssessmentAttemptResultResponse> approve(@PathVariable UUID attemptId) {
        return ResponseEntity.ok(attemptService.approveResult(attemptId));
    }

    @PostMapping("/{attemptId}/publish")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_PUBLISH_RESULTS')")
    public ResponseEntity<AssessmentAttemptResultResponse> publish(@PathVariable UUID attemptId) {
        return ResponseEntity.ok(attemptService.publishResult(attemptId));
    }

    @PostMapping("/{attemptId}/correct")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CORRECT_RESULTS')")
    public ResponseEntity<AssessmentAttemptResultResponse> correct(
            @PathVariable UUID attemptId,
            @Valid @RequestBody AssessmentResultCorrectionRequest request) {
        return ResponseEntity.ok(attemptService.correctResult(
                attemptId, request.reason(), request.correctedTotalAwarded()));
    }

    @GetMapping("/{attemptId}/transfer-status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_VIEW')")
    public ResponseEntity<CbtTransferStatusResponse> transferStatus(
            @PathVariable UUID attemptId) {
        return ResponseEntity.ok(transferService.status(attemptId));
    }

    @PostMapping("/{attemptId}/reconcile-transfer")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CBT_RECONCILE')")
    public ResponseEntity<ScoreResponse> reconcileTransfer(
            @PathVariable UUID attemptId,
            @Valid @RequestBody CbtTransferReconciliationRequest request) {
        var score = transferService.reconcile(attemptId, request.reason());
        return ResponseEntity.ok(new ScoreResponse(
                score.getId(), score.getStudentProfile().getId(),
                score.getAssessmentConfig().getId(), score.getClassSection().getId(),
                score.getScoreEarned(), score.getRecordedBy(),
                Boolean.TRUE.equals(score.getSubmitted()),
                score.getRecordedAt(), score.getUpdatedAt()));
    }

    @PostMapping("/{attemptId}/transfer")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_CREATE')")
    public ResponseEntity<ScoreResponse> transfer(@PathVariable UUID attemptId) {
        var score = transferService.transfer(attemptId);
        return ResponseEntity.ok(new ScoreResponse(
                score.getId(), score.getStudentProfile().getId(),
                score.getAssessmentConfig().getId(), score.getClassSection().getId(),
                score.getScoreEarned(), score.getRecordedBy(),
                Boolean.TRUE.equals(score.getSubmitted()),
                score.getRecordedAt(), score.getUpdatedAt()));
    }
}
