package com.empuci.school_mgt_system.modules.academic.assessment.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentInvigilatorRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentSessionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.BulkAssessmentSessionsRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.CandidateAllocationRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.CreateAssessmentRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.UpdateAssessmentRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentVersionCorrectionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentSessionStatusChangeRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateCheckInRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.ManualAssessmentCandidateCheckInRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCheckInResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCheckInStatusResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentChangeResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDetailResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentInvigilatorResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionChangeHistoryResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentVersionDetailResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentVersionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateIdentityPreviewRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateIdentityRejectRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateIdentityPreviewResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentCandidateService;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentCandidateCheckInService;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentInvigilatorService;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentService;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentSessionService;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ScheduleValidationResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/assessments")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "assessments", displayName = "assessments")
public class AssessmentController {

    private final AssessmentService assessmentService;
    private final AssessmentSessionService sessionService;
    private final AssessmentCandidateService candidateService;
    private final AssessmentCandidateCheckInService candidateCheckInService;
    private final AssessmentInvigilatorService invigilatorService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<List<AssessmentSummaryResponse>> list(
            @RequestParam(required = false) UUID academicSessionId,
            @RequestParam(required = false) UUID termId,
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(assessmentService.list(academicSessionId, termId, activeOnly));
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CREATE')")
    public ResponseEntity<AssessmentSummaryResponse> create(
            @Valid @RequestBody CreateAssessmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(assessmentService.create(request));
    }

    @GetMapping("/{assessmentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<AssessmentDetailResponse> get(@PathVariable UUID assessmentId) {
        return ResponseEntity.ok(assessmentService.get(assessmentId));
    }

    @PatchMapping("/{assessmentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_UPDATE')")
    public ResponseEntity<AssessmentSummaryResponse> update(
            @PathVariable UUID assessmentId,
            @Valid @RequestBody UpdateAssessmentRequest request) {
        return ResponseEntity.ok(assessmentService.update(assessmentId, request));
    }

    @DeleteMapping("/{assessmentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_DELETE')")
    public ResponseEntity<Void> delete(@PathVariable UUID assessmentId) {
        assessmentService.delete(assessmentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{assessmentId}/versions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<List<AssessmentVersionResponse>> listVersions(
            @PathVariable UUID assessmentId) {
        return ResponseEntity.ok(assessmentService.listVersions(assessmentId));
    }

    @PostMapping("/{assessmentId}/versions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_PUBLISH')")
    public ResponseEntity<AssessmentVersionDetailResponse> createVersion(
            @PathVariable UUID assessmentId,
            @Valid @RequestBody AssessmentVersionCorrectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(assessmentService.createVersion(assessmentId, request.reason()));
    }

    @GetMapping("/{assessmentId}/versions/{versionId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<AssessmentVersionDetailResponse> getVersion(
            @PathVariable UUID assessmentId, @PathVariable UUID versionId) {
        return ResponseEntity.ok(assessmentService.getVersion(assessmentId, versionId));
    }

    @PostMapping("/{assessmentId}/versions/{versionId}/validate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_UPDATE')")
    public ResponseEntity<ScheduleValidationResponse> validate(
            @PathVariable UUID assessmentId, @PathVariable UUID versionId) {
        return ResponseEntity.ok(assessmentService.validateVersion(assessmentId, versionId));
    }

    @PostMapping("/{assessmentId}/versions/{versionId}/publish")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_PUBLISH')")
    public ResponseEntity<AssessmentVersionDetailResponse> publish(
            @PathVariable UUID assessmentId, @PathVariable UUID versionId) {
        return ResponseEntity.ok(assessmentService.publish(assessmentId, versionId));
    }

    @GetMapping("/{assessmentId}/changes")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<List<AssessmentChangeResponse>> changes(
            @PathVariable UUID assessmentId) {
        return ResponseEntity.ok(assessmentService.changes(assessmentId));
    }

    @GetMapping("/{assessmentId}/sessions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<List<AssessmentSessionResponse>> listSessions(
            @PathVariable UUID assessmentId,
            @RequestParam(required = false) UUID versionId) {
        return ResponseEntity.ok(sessionService.list(assessmentId, versionId));
    }

    @PostMapping("/{assessmentId}/sessions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_UPDATE')")
    public ResponseEntity<AssessmentSessionResponse> createSession(
            @PathVariable UUID assessmentId,
            @Valid @RequestBody AssessmentSessionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(sessionService.create(assessmentId, request));
    }

    @PostMapping("/{assessmentId}/sessions/bulk")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_UPDATE')")
    public ResponseEntity<List<AssessmentSessionResponse>> bulkSessions(
            @PathVariable UUID assessmentId,
            @Valid @RequestBody BulkAssessmentSessionsRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(sessionService.bulkCreate(assessmentId, request));
    }

    @PutMapping("/{assessmentId}/sessions/{sessionId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_UPDATE')")
    public ResponseEntity<AssessmentSessionResponse> updateSession(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId,
            @Valid @RequestBody AssessmentSessionRequest request) {
        return ResponseEntity.ok(sessionService.update(assessmentId, sessionId, request));
    }

    @DeleteMapping("/{assessmentId}/sessions/{sessionId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_UPDATE')")
    public ResponseEntity<Void> deleteSession(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        sessionService.delete(assessmentId, sessionId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{assessmentId}/sessions/{sessionId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_PUBLISH')")
    public ResponseEntity<AssessmentSessionResponse> changeSessionStatus(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @Valid @RequestBody AssessmentSessionStatusChangeRequest request) {
        return ResponseEntity.ok(
                sessionService.changePublishedSession(assessmentId, sessionId, request));
    }

    @GetMapping("/{assessmentId}/sessions/{sessionId}/change-history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<List<AssessmentSessionChangeHistoryResponse>> sessionChangeHistory(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(sessionService.changeHistory(assessmentId, sessionId));
    }

    @GetMapping("/{assessmentId}/sessions/{sessionId}/candidates")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_CANDIDATES')")
    public ResponseEntity<List<AssessmentCandidateResponse>> listCandidates(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(candidateService.list(assessmentId, sessionId));
    }

    @PostMapping("/{assessmentId}/sessions/{sessionId}/candidates")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_CANDIDATES')")
    public ResponseEntity<List<AssessmentCandidateResponse>> allocateCandidates(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId,
            @Valid @RequestBody CandidateAllocationRequest request) {
        return ResponseEntity.ok(candidateService.allocate(assessmentId, sessionId, request));
    }

    @DeleteMapping("/{assessmentId}/sessions/{sessionId}/candidates/{candidateId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_CANDIDATES')")
    public ResponseEntity<Void> removeCandidate(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId,
            @PathVariable UUID candidateId) {
        candidateService.remove(assessmentId, sessionId, candidateId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{assessmentId}/sessions/{sessionId}/check-ins")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId) "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentCandidateCheckInResponse> checkInCandidate(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @Valid @RequestBody AssessmentCandidateCheckInRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                candidateCheckInService.checkIn(
                        assessmentId, sessionId, request.studentCardToken(),
                        Boolean.TRUE.equals(request.visualConfirmed())));
    }

    @PostMapping("/{assessmentId}/sessions/{sessionId}/check-ins/identity-preview")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId) "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentCandidateIdentityPreviewResponse> previewCandidateIdentity(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @Valid @RequestBody AssessmentCandidateIdentityPreviewRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(candidateCheckInService.previewIdentity(
                        assessmentId, sessionId, request.studentCardToken()));
    }

    @GetMapping("/{assessmentId}/sessions/{sessionId}/check-ins/identity-preview/{candidateId}/photo")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId) "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<byte[]> candidateIdentityPhoto(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @PathVariable UUID candidateId) {
        var photo = candidateCheckInService.identityPreviewPhoto(assessmentId, sessionId, candidateId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .body(photo.bytes());
    }

    @PostMapping("/{assessmentId}/sessions/{sessionId}/check-ins/identity-preview/rejections")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId) "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<Void> rejectCandidateIdentity(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @Valid @RequestBody AssessmentCandidateIdentityRejectRequest request) {
        candidateCheckInService.rejectIdentity(assessmentId, sessionId, request.candidateId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{assessmentId}/sessions/{sessionId}/check-ins")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId) "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<List<AssessmentCandidateCheckInStatusResponse>> checkInStatuses(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(candidateCheckInService.listCheckInStatuses(assessmentId, sessionId));
    }

    @PostMapping("/{assessmentId}/sessions/{sessionId}/check-ins/manual")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId) "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentCandidateCheckInResponse> checkInCandidateManually(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @Valid @RequestBody ManualAssessmentCandidateCheckInRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(candidateCheckInService.checkInManually(
                assessmentId, sessionId, request.candidateId(), request.reason()));
    }

    @GetMapping("/{assessmentId}/sessions/{sessionId}/invigilators")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<List<AssessmentInvigilatorResponse>> listInvigilators(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(invigilatorService.list(assessmentId, sessionId));
    }

    @PostMapping("/{assessmentId}/sessions/{sessionId}/invigilators")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<List<AssessmentInvigilatorResponse>> assignInvigilator(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId,
            @Valid @RequestBody AssessmentInvigilatorRequest request) {
        return ResponseEntity.ok(invigilatorService.assign(assessmentId, sessionId, request));
    }

    @DeleteMapping("/{assessmentId}/sessions/{sessionId}/invigilators/{invigilatorId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<Void> removeInvigilator(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId,
            @PathVariable UUID invigilatorId) {
        invigilatorService.remove(assessmentId, sessionId, invigilatorId);
        return ResponseEntity.noContent().build();
    }
}
