package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptAnswerRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptEventRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptNavigationRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptAnswerResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptResultResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptResumeResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptService;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentDeviceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/public/assessment-attempts")
@RequiredArgsConstructor
public class AssessmentAttemptClientController {

    private final AssessmentAttemptService attemptService;

    @GetMapping("/resume")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentAttemptResumeResponse> resume(
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(attemptService.resume(candidateToken, deviceToken));
    }

    @PostMapping("/sessions/{sessionId}/start")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentAttemptResponse> start(
            @PathVariable UUID sessionId,
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(attemptService.start(sessionId, candidateToken, deviceToken));
    }

    @PostMapping("/practice/sessions/{sessionId}/start")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentAttemptResponse> startPractice(
            @PathVariable UUID sessionId,
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(attemptService.startPractice(sessionId, candidateToken, deviceToken));
    }

    @PutMapping("/{attemptId}/answers")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentAttemptAnswerResponse> saveAnswer(
            @PathVariable UUID attemptId,
            @Valid @RequestBody AssessmentAttemptAnswerRequest request,
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(attemptService.saveAnswer(attemptId, request, candidateToken, deviceToken));
    }

    @PutMapping("/{attemptId}/navigation")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentAttemptResponse> navigate(
            @PathVariable UUID attemptId,
            @Valid @RequestBody AssessmentAttemptNavigationRequest request,
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(attemptService.navigate(attemptId, request, candidateToken, deviceToken));
    }

    @PostMapping("/{attemptId}/events")
    @PreAuthorize("permitAll()")
    public ResponseEntity<Void> recordEvent(
            @PathVariable UUID attemptId,
            @Valid @RequestBody AssessmentAttemptEventRequest request,
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken) {
        attemptService.recordEvent(attemptId, request, candidateToken, deviceToken);
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/{attemptId}/submit")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentAttemptResultResponse> submit(
            @PathVariable UUID attemptId,
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(attemptService.submit(attemptId, candidateToken, deviceToken));
    }
}
