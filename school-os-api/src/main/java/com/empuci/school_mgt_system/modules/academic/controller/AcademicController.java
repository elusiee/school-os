package com.empuci.school_mgt_system.modules.academic.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.dto.request.*;
import com.empuci.school_mgt_system.modules.academic.dto.response.AcademicSessionResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.TermResponse;
import com.empuci.school_mgt_system.modules.academic.service.AcademicService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/academic-sessions")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "academic_sessions", displayName = "academic sessions")
public class AcademicController {

    private final AcademicService academicService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ACADEMIC_SESSION_VIEW')")
    public ResponseEntity<List<AcademicSessionResponse>> listSessions(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(includeArchived ? academicService.getAllSessionsIncludingArchived() : academicService.getAllSessions());
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ACADEMIC_SESSION_CREATE')")
    public ResponseEntity<AcademicSessionResponse> createSession(@Valid @RequestBody AcademicSessionCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(academicService.createSession(request));
    }

    @GetMapping("/{sessionId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ACADEMIC_SESSION_VIEW')")
    public ResponseEntity<AcademicSessionResponse> getSession(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(academicService.getSessionById(sessionId));
    }

    @PatchMapping("/{sessionId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ACADEMIC_SESSION_UPDATE')")
    public ResponseEntity<AcademicSessionResponse> updateSession(
            @PathVariable UUID sessionId,
            @Valid @RequestBody AcademicSessionUpdateRequest request) {
        return ResponseEntity.ok(academicService.updateSession(sessionId, request));
    }

    @PostMapping("/{sessionId}/activate")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ACADEMIC_SESSION_UPDATE')")
    public ResponseEntity<AcademicSessionResponse> activateSession(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(academicService.activateSession(sessionId));
    }

    @PostMapping("/{sessionId}/reactivate")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ACADEMIC_SESSION_UPDATE')")
    public ResponseEntity<AcademicSessionResponse> reactivateSession(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(academicService.reactivateSession(sessionId));
    }

    @DeleteMapping("/{sessionId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'ACADEMIC_SESSION_DELETE')")
    public ResponseEntity<Void> deleteSession(@PathVariable UUID sessionId) {
        academicService.deleteSession(sessionId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{sessionId}/terms")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TERM_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'ACADEMIC_SESSION_VIEW')")
    public ResponseEntity<List<TermResponse>> listTerms(@PathVariable UUID sessionId, @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(academicService.getTermsForSession(sessionId, includeArchived));
    }

    @PostMapping("/{sessionId}/terms")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'TERM_CREATE')")
    public ResponseEntity<TermResponse> createTerm(
            @PathVariable UUID sessionId,
            @Valid @RequestBody TermCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(academicService.createTerm(sessionId, request));
    }

    @PatchMapping("/terms/{termId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'TERM_UPDATE')")
    public ResponseEntity<TermResponse> updateTerm(
            @PathVariable UUID termId,
            @Valid @RequestBody TermUpdateRequest request) {
        return ResponseEntity.ok(academicService.updateTerm(termId, request));
    }

    @PostMapping("/terms/{termId}/activate")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'TERM_UPDATE')")
    public ResponseEntity<TermResponse> activateTerm(@PathVariable UUID termId) {
        return ResponseEntity.ok(academicService.activateTerm(termId));
    }

    @PostMapping("/terms/{termId}/restore")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'TERM_UPDATE')")
    public ResponseEntity<TermResponse> restoreTerm(@PathVariable UUID termId) {
        return ResponseEntity.ok(academicService.restoreTerm(termId));
    }

    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'TERM_UPDATE')")
    @PatchMapping("/terms/{termId}/status")
    public ResponseEntity<TermResponse> updateTermStatus(
            @PathVariable UUID termId,
            @Valid @RequestBody TermStatusUpdateRequest request) {
        return ResponseEntity.ok(academicService.updateTermStatus(termId, request));
    }

    @DeleteMapping("/terms/{termId}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'TERM_DELETE')")
    public ResponseEntity<Void> deleteTerm(@PathVariable UUID termId) {
        academicService.deleteTerm(termId);
        return ResponseEntity.noContent().build();
    }
}
