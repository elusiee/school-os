package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentComputerCreateRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentComputerStatusRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateCodePolicyRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceLeaseRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceRecoveryRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceLeaseReleaseRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCodePolicyResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCredentialResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentComputerCreatedResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentComputerResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentComputerStatusResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDeviceLeaseResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDeviceEnrollmentCodeResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentDeviceService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/assessment-computers")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.CBT_ASSESSMENTS, displayName = "CBT and assessment devices")
public class AssessmentComputerController {

    private final AssessmentDeviceService deviceService;

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES')")
    public ResponseEntity<AssessmentComputerCreatedResponse> register(
            @Valid @RequestBody AssessmentComputerCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(deviceService.createComputer(request));
    }

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES')")
    public ResponseEntity<List<AssessmentComputerResponse>> list(@RequestParam UUID venueId) {
        return ResponseEntity.ok(deviceService.listComputers(venueId));
    }

    @GetMapping("/candidate-code-policy")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ASSESSMENT_MANAGE_VENUES')")
    public ResponseEntity<AssessmentCandidateCodePolicyResponse> candidateCodePolicy() {
        return ResponseEntity.ok(deviceService.candidateCodePolicy());
    }

    @PutMapping("/candidate-code-policy")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ASSESSMENT_MANAGE_VENUES') "
            + "and @authorizationEvaluator.hasOrganizationPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentCandidateCodePolicyResponse> updateCandidateCodePolicy(
            @Valid @RequestBody AssessmentCandidateCodePolicyRequest request) {
        return ResponseEntity.ok(deviceService.updateCandidateCodePolicy(request));
    }

    @PatchMapping("/{computerId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES')")
    public ResponseEntity<AssessmentComputerResponse> updateStatus(
            @PathVariable UUID computerId,
            @Valid @RequestBody AssessmentComputerStatusRequest request) {
        return ResponseEntity.ok(deviceService.updateOperationalStatus(
                computerId, request.status(), request.reason()));
    }

    @PostMapping("/{computerId}/enrollment-code")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES')")
    public ResponseEntity<AssessmentDeviceEnrollmentCodeResponse> rotateEnrollmentCode(
            @PathVariable UUID computerId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(deviceService.rotateEnrollmentCode(computerId));
    }

    @GetMapping("/assessments/{assessmentId}/sessions/{sessionId}/status")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId) "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<List<AssessmentComputerStatusResponse>> sessionStatus(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(deviceService.sessionComputerStatus(assessmentId, sessionId));
    }

    @PostMapping("/assessments/{assessmentId}/sessions/{sessionId}/computers/{computerId}/assignments")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId) "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentDeviceLeaseResponse> assignCandidate(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @PathVariable UUID computerId,
            @Valid @RequestBody AssessmentDeviceLeaseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(deviceService.assignCandidate(
                assessmentId, sessionId, computerId, request.candidateId(), request.reason()));
    }

    @PostMapping("/assessments/{assessmentId}/sessions/{sessionId}/leases/{leaseId}/credential")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId) "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentCandidateCredentialResponse> issueCredential(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @PathVariable UUID leaseId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(deviceService.issueCandidateCode(assessmentId, sessionId, leaseId));
    }

    @PostMapping("/assessments/{assessmentId}/sessions/{sessionId}/leases/{leaseId}/recover")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES') "
            + "and @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentDeviceLeaseResponse> recoverAssignment(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @PathVariable UUID leaseId,
            @Valid @RequestBody AssessmentDeviceRecoveryRequest request) {
        return ResponseEntity.ok(deviceService.recoverAssignment(
                assessmentId, sessionId, leaseId, request.replacementComputerId(),
                request.studentCardToken(), request.reason()));
    }

    @PostMapping("/assessments/{assessmentId}/sessions/{sessionId}/leases/{leaseId}/release")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES') "
            + "and @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentDeviceLeaseResponse> releaseAssignment(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @PathVariable UUID leaseId,
            @Valid @RequestBody AssessmentDeviceLeaseReleaseRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                deviceService.releaseAssignment(assessmentId, sessionId, leaseId, request.reason()));
    }
}
