package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentManualMarkRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptResetRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptResultResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentManualMarkResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptService;
import com.empuci.school_mgt_system.modules.grading.service.CbtScoreTransferService;
import com.empuci.school_mgt_system.modules.grading.dto.ScoreResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/assessment-results")
@RequiredArgsConstructor
public class AssessmentResultController {

    private final AssessmentAttemptService attemptService;
    private final CbtScoreTransferService transferService;

    @PostMapping("/{attemptId}/marks")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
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

    @PostMapping("/{attemptId}/reset")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_ATTEMPT_RESET')")
    public ResponseEntity<Void> reset(
            @PathVariable UUID attemptId,
            @Valid @RequestBody AssessmentAttemptResetRequest request) {
        attemptService.resetAttempt(attemptId, request.reason());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{attemptId}/approve")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CONFIG_MANAGE')")
    public ResponseEntity<AssessmentAttemptResultResponse> approve(@PathVariable UUID attemptId) {
        return ResponseEntity.ok(attemptService.approveResult(attemptId));
    }

    @PostMapping("/{attemptId}/publish")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CONFIG_MANAGE')")
    public ResponseEntity<AssessmentAttemptResultResponse> publish(@PathVariable UUID attemptId) {
        return ResponseEntity.ok(attemptService.publishResult(attemptId));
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
