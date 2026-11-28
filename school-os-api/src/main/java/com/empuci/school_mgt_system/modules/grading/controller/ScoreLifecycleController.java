package com.empuci.school_mgt_system.modules.grading.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.grading.dto.ScoreCreateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.ScoreResponse;
import com.empuci.school_mgt_system.modules.grading.dto.request.SubjectClassScoreEntryRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.SubjectScoreEntryRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.SubjectAssessmentsResponse;
import com.empuci.school_mgt_system.modules.grading.service.ScoreLifecycleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/grading/scores")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "score_entry", displayName = "score entry")
public class ScoreLifecycleController {
    private final ScoreLifecycleService service;

    /**
     * Lists server-persisted scores for one register and assessment. This is used to recover
     * drafts after leaving the screen or after an ambiguous save/duplicate response.
     */
    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_VIEW')")
    public ResponseEntity<List<ScoreResponse>> listExisting(
            @RequestParam UUID classSectionId,
            @RequestParam UUID assessmentConfigId) {
        return ResponseEntity.ok(service.listForRegister(classSectionId, assessmentConfigId));
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_CREATE')")
    public ResponseEntity<ScoreResponse> create(@Valid @RequestBody ScoreCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_DELETE')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_SUBMIT')")
    public ScoreResponse submit(@PathVariable UUID id) {
        return service.submit(id);
    }

    @PostMapping("/subject")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_CREATE')")
    public ResponseEntity<List<ScoreResponse>> enterSubjectScores(
            @Valid @RequestBody SubjectScoreEntryRequest request) {
        return ResponseEntity.ok(service.upsertForSubject(request));
    }

    @GetMapping("/subject")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_VIEW')")
    public ResponseEntity<List<ScoreResponse>> listSubjectScores(
            @RequestParam UUID classSectionId,
            @RequestParam UUID subjectId,
            @RequestParam UUID termId) {
        return ResponseEntity.ok(service.listForSubjectRegister(classSectionId, subjectId, termId));
    }

    @PostMapping("/subject/batch")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_CREATE')")
    public ResponseEntity<List<ScoreResponse>> enterSubjectScoresBatch(
            @Valid @RequestBody SubjectClassScoreEntryRequest request) {
        return ResponseEntity.ok(service.upsertForSubjectBatch(request));
    }

    @GetMapping("/subject/assessments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_VIEW')")
    public ResponseEntity<SubjectAssessmentsResponse> listSubjectAssessments(
            @RequestParam UUID classSectionId,
            @RequestParam UUID subjectId,
            @RequestParam UUID termId) {
        return ResponseEntity.ok(service.listEligibleAssessments(classSectionId, subjectId, termId));
    }
}
