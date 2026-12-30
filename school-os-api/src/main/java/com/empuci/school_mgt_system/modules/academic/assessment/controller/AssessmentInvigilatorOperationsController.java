package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssignedAssessmentSessionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentCandidateService;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentInvigilatorAssignmentAccessService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/assessment-invigilations")
@RequiredArgsConstructor
@RequiresEntitlement(code = "assessments", displayName = "assessments")
public class AssessmentInvigilatorOperationsController {

    private final AssessmentInvigilatorAssignmentAccessService invigilatorAccess;
    private final AssessmentCandidateService candidateService;

    @GetMapping("/my-sessions")
    @PreAuthorize("isFullyAuthenticated()")
    public ResponseEntity<List<AssignedAssessmentSessionResponse>> mySessions() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(invigilatorAccess.listMyEligibleSessions());
    }

    @GetMapping("/assessments/{assessmentId}/sessions/{sessionId}/candidates")
    @PreAuthorize("@assessmentInvigilatorAssignmentAccessService.isAssigned(authentication, #assessmentId, #sessionId)")
    public ResponseEntity<List<AssessmentCandidateResponse>> candidates(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(candidateService.listForAssignedInvigilator(assessmentId, sessionId));
    }
}
