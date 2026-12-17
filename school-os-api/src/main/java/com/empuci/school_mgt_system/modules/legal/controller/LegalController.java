package com.empuci.school_mgt_system.modules.legal.controller;

import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.*;
import com.empuci.school_mgt_system.modules.legal.service.DataSubjectRequestService;
import com.empuci.school_mgt_system.modules.legal.service.LegalAcceptanceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** School-facing legal endpoints: /{schoolSlug}/api/v1/legal/... (signed-in users). */
@RestController
@RequestMapping("/legal")
@RequiredArgsConstructor
public class LegalController {

    private final LegalAcceptanceService acceptanceService;
    private final DataSubjectRequestService requestService;

    /** What the signed-in user and their school still have to accept (show a prompt when any item has accepted=false). */
    @GetMapping("/requirements")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<RequirementResponse>> requirements() {
        return ResponseEntity.ok(acceptanceService.requirements());
    }

    /** Click-wrap acceptance of the CURRENT version. School-level agreements need LEGAL_ACCEPT. */
    @PostMapping("/acceptances")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AcceptanceResponse> accept(
            @Valid @RequestBody AcceptRequest request,
            HttpServletRequest http
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(acceptanceService.accept(
                request.versionId(), http.getRemoteAddr(), http.getHeader("User-Agent")));
    }

    /** The school's acceptance history. */
    @GetMapping("/acceptances")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'LEGAL_VIEW')")
    public ResponseEntity<Page<AcceptanceResponse>> history(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(acceptanceService.history(
                PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100))));
    }

    /** "Request / delete my data" for a signed-in user. */
    @PostMapping("/data-requests")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<RequestReceivedResponse> dataRequest(@Valid @RequestBody CreateOwnRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(requestService.createForCurrentUser(request));
    }
}
