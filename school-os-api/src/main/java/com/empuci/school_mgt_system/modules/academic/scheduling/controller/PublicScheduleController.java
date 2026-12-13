package com.empuci.school_mgt_system.modules.academic.scheduling.controller;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicAssessmentResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicTimetableResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.PublicScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Public, GET-only schedule access. These routes are excluded from the tenant/branch
 * interceptors and permitted unauthenticated in SecurityConfig; the organisation is resolved
 * from the school slug and the branch is resolved explicitly or from the school default.
 *
 * <p>Responses are never cached: disabling public access must take effect immediately, and a
 * cached copy of a previously enabled schedule would bypass that revocation.</p>
 */
@RestController
@RequestMapping("/public")
@RequiredArgsConstructor
public class PublicScheduleController {

    private final PublicScheduleService publicScheduleService;

    @GetMapping("/timetable")
    public ResponseEntity<PublicTimetableResponse> timetable(
            @PathVariable("schoolSlug") String schoolSlug,
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) UUID sessionId,
            @RequestParam(required = false) UUID termId) {
        PublicTimetableResponse response =
                publicScheduleService.timetable(schoolSlug, branchId, sessionId, termId);
        return publicResponse(response.searchEngineIndexing(), response);
    }

    @GetMapping("/assessments")
    public ResponseEntity<PublicAssessmentResponse> assessments(
            @PathVariable("schoolSlug") String schoolSlug,
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) UUID sessionId,
            @RequestParam(required = false) UUID termId,
            @RequestParam(required = false) UUID assessmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        PublicAssessmentResponse response =
                publicScheduleService.assessments(schoolSlug, branchId, sessionId, termId, assessmentId, from, to);
        return publicResponse(response.searchEngineIndexing(), response);
    }

    private <T> ResponseEntity<T> publicResponse(boolean indexingAllowed, T body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Robots-Tag", indexingAllowed ? "all" : "noindex, nofollow")
                .header("Vary", "X-Active-Branch")
                .body(body);
    }
}
