package com.empuci.school_mgt_system.modules.academic.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.dto.response.MissedAttendanceResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSubjectAllocationResponse;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.modules.academic.dto.request.*;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceReportResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceRecordResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceStudentCardScanResponse;
import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.service.AttendanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@RestController
@RequestMapping("/attendance")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "attendance", displayName = "attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;

    @GetMapping("/subject-allocations")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_MARK') or @authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_REPORT')")
    public ResponseEntity<List<AttendanceSubjectAllocationResponse>> subjectAllocations() {
        return ResponseEntity.ok(attendanceService.subjectAllocationsForCurrentUser());
    }

    @PostMapping("/daily")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_MARK')")
    public ResponseEntity<List<AttendanceRecordResponse>> recordDailyBatch(@Valid @RequestBody AttendanceDailyBatchRequest request) {
        AuthenticatedUser principal = (AuthenticatedUser) Objects.requireNonNull(SecurityContextHolder.getContext().getAuthentication()).getPrincipal();
        assert principal != null;
        UUID currentStaffUserId = principal.userId();

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attendanceService.saveDailyBatch(request, currentStaffUserId));
    }

    @PostMapping("/subject")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_MARK')")
    public ResponseEntity<List<AttendanceRecordResponse>> recordSubjectBatch(@Valid @RequestBody AttendanceSubjectBatchRequest request) {
        AuthenticatedUser principal = (AuthenticatedUser) Objects.requireNonNull(SecurityContextHolder.getContext().getAuthentication()).getPrincipal();
        assert principal != null;
        UUID currentStaffUserId = principal.userId();

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attendanceService.saveSubjectBatch(request, currentStaffUserId));
    }

    @PostMapping("/student-card/scan")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_MARK')")
    public ResponseEntity<AttendanceStudentCardScanResponse> resolveStudentCard(
            @Valid @RequestBody AttendanceStudentCardScanRequest request) {
        return ResponseEntity.ok(attendanceService.resolveStudentCard(request));
    }

    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_VIEW') or @authorizationEvaluator.canAccessStudentData(#studentId)")
    @GetMapping("/student/{studentId}")
    public ResponseEntity<AttendanceSummaryResponse> getStudentSummary(
            @PathVariable UUID studentId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return ResponseEntity.ok(attendanceService.getStudentSummary(studentId, from, to));
    }

    @GetMapping("/missed")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_VIEW')")
    public ResponseEntity<Page<MissedAttendanceResponse>> getMissedAttendanceRecords(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
                attendanceService.getMissedAttendanceRecords(
                        PageRequest.of(page, size)
                )
        );
    }

    @PatchMapping("/{recordId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_UPDATE')")
    public ResponseEntity<AttendanceReportResponse.AttendanceLine> update(@PathVariable UUID recordId,
                                                    @Valid @RequestBody AttendanceUpdateRequest request) {
        AttendanceRecordResponse record = attendanceService.updateRecord(recordId, request);
        return ResponseEntity.ok(new AttendanceReportResponse.AttendanceLine(record.id(),
                record.studentProfileId(), record.date(), record.status(),
                record.subjectId()));
    }

    @DeleteMapping("/{recordId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_DELETE')")
    public ResponseEntity<Void> delete(@PathVariable UUID recordId) {
        attendanceService.deleteRecord(recordId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/report")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_REPORT') or @authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_VIEW')")
    public ResponseEntity<AttendanceReportResponse> report(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return ResponseEntity.ok(attendanceService.report(from, to));
    }

    @GetMapping(value = "/report/export", produces = "text/csv")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_EXPORT')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "report_export", displayName = "report export")
    public ResponseEntity<String> export(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        AttendanceReportResponse report = attendanceService.reportForExport(from, to);
        StringBuilder csv = new StringBuilder("id,studentId,date,status,subjectId\n");
        report.records().forEach(r -> csv.append(r.id()).append(',')
                .append(r.studentId()).append(',').append(r.date()).append(',')
                .append(r.status()).append(',').append(r.subjectId()).append('\n'));
        return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=attendance.csv").body(csv.toString());
    }
}
