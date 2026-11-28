package com.empuci.school_mgt_system.modules.academic.scheduling.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.PersonalTimetableResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.StudentAssessmentScheduleResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.PersonalScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class PersonalScheduleController {

    private final PersonalScheduleService personalScheduleService;

    @GetMapping("/me/timetable")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "timetables", displayName = "timetables")
    public ResponseEntity<List<PersonalTimetableResponse>> myTimetable(
            @RequestParam(required = false) UUID termId) {
        return ResponseEntity.ok(personalScheduleService.myTimetable(termId));
    }

    @GetMapping("/me/assessments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_SCHEDULE_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "assessments", displayName = "assessments")
    public ResponseEntity<List<AssessmentSessionResponse>> myAssessments(
            @RequestParam(required = false) UUID termId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(personalScheduleService.myAssessments(termId, from, to));
    }

    @GetMapping("/me/invigilation")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_SCHEDULE_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "assessments", displayName = "assessments")
    public ResponseEntity<List<AssessmentSessionResponse>> myInvigilation(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(personalScheduleService.myInvigilation(from, to));
    }

    @GetMapping("/children/{studentId}/timetable")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "parent_portal", displayName = "parent portal")
    public ResponseEntity<List<PersonalTimetableResponse>> childTimetable(
            @PathVariable UUID studentId,
            @RequestParam(required = false) UUID termId) {
        return ResponseEntity.ok(personalScheduleService.childTimetable(studentId, termId));
    }

    @GetMapping("/children/{studentId}/assessments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_SCHEDULE_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "parent_portal", displayName = "parent portal")
    public ResponseEntity<StudentAssessmentScheduleResponse> childAssessments(
            @PathVariable UUID studentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(personalScheduleService.childAssessments(studentId, from, to));
    }
}
