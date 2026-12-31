package com.empuci.school_mgt_system.modules.hostel.controller;

import com.empuci.school_mgt_system.modules.hostel.dto.HostelOperationsDtos.*;
import com.empuci.school_mgt_system.modules.hostel.entity.HostelLeaveRequest;
import com.empuci.school_mgt_system.modules.hostel.service.HostelMealService;
import com.empuci.school_mgt_system.modules.hostel.service.HostelRollCallAndLeaveService;
import com.empuci.school_mgt_system.modules.hostel.service.HostelWelfareAndMaintenanceService;
import com.empuci.school_mgt_system.modules.media.service.RestrictedAttachmentService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Phase D — Hostel Operations (H3 Roll Call & Leave Approval, H4 Meals & Restricted Dietary,
 * H5 Restricted Welfare & Facilities Maintenance).
 */
@RestController
@RequestMapping("/hostel")
@RequiredArgsConstructor
public class HostelOperationsController {

    private final HostelRollCallAndLeaveService rollCallAndLeaveService;
    private final HostelMealService mealService;
    private final HostelWelfareAndMaintenanceService welfareAndMaintenanceService;

    // ---------------- H3 Roll Call ----------------
    @GetMapping("/roll-calls")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ROLL_CALL_VIEW')")
    public ResponseEntity<List<RollCallSessionResponse>> listRollCalls(@RequestParam(required = false) LocalDate date) {
        return ResponseEntity.ok(rollCallAndLeaveService.listSessions(requireOrg(), requireBranch(), date));
    }

    @PostMapping("/roll-calls")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ROLL_CALL_RECORD')")
    public ResponseEntity<RollCallSessionResponse> openRollCall(@Valid @RequestBody OpenRollCallRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(rollCallAndLeaveService.openSession(requireOrg(), requireBranch(), request));
    }

    @GetMapping("/roll-calls/{sessionId}/entries")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ROLL_CALL_VIEW')")
    public ResponseEntity<List<RollCallEntryResponse>> listRollCallEntries(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(rollCallAndLeaveService.listEntries(requireOrg(), requireBranch(), sessionId));
    }

    @PutMapping("/roll-calls/{sessionId}/entries/{studentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ROLL_CALL_RECORD')")
    public ResponseEntity<RollCallEntryResponse> recordRollCallEntry(
            @PathVariable UUID sessionId, @PathVariable UUID studentId,
            @Valid @RequestBody RecordRollCallEntryRequest request) {
        return ResponseEntity.ok(rollCallAndLeaveService.recordEntry(requireOrg(), requireBranch(), sessionId, studentId, request));
    }

    @PostMapping("/roll-calls/entries/{entryId}/correct")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ROLL_CALL_CORRECT')")
    public ResponseEntity<RollCallEntryResponse> correctRollCallEntry(
            @PathVariable UUID entryId, @Valid @RequestBody CorrectRollCallEntryRequest request) {
        return ResponseEntity.ok(rollCallAndLeaveService.correctEntry(requireOrg(), requireBranch(), entryId, request));
    }

    @GetMapping("/roll-calls/entries/{entryId}/history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ROLL_CALL_VIEW')")
    public ResponseEntity<List<RollCallHistoryResponse>> rollCallEntryHistory(@PathVariable UUID entryId) {
        return ResponseEntity.ok(rollCallAndLeaveService.entryHistory(requireOrg(), requireBranch(), entryId));
    }

    @PostMapping("/roll-calls/{sessionId}/close")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ROLL_CALL_CLOSE')")
    public ResponseEntity<RollCallSessionResponse> closeRollCall(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(rollCallAndLeaveService.closeSession(requireOrg(), requireBranch(), sessionId));
    }

    // ---------------- H3 Leave / Exeat (approval only; D8 gates departure/return) ----------------
    @GetMapping("/leave-requests")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_LEAVE_VIEW')")
    public ResponseEntity<List<LeaveResponse>> listLeaves(
            @RequestParam(required = false) HostelLeaveRequest.Status status) {
        return ResponseEntity.ok(rollCallAndLeaveService.listLeaves(requireOrg(), requireBranch(), status));
    }

    @PostMapping("/leave-requests")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_LEAVE_CREATE')")
    public ResponseEntity<LeaveResponse> createLeave(@Valid @RequestBody CreateLeaveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(rollCallAndLeaveService.createLeave(requireOrg(), requireBranch(), request));
    }

    @PostMapping("/leave-requests/{leaveId}/guardian-authorisation")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_LEAVE_REVIEW')")
    public ResponseEntity<LeaveResponse> authoriseLeave(
            @PathVariable UUID leaveId, @Valid @RequestBody LeaveGuardianAuthRequest request) {
        return ResponseEntity.ok(rollCallAndLeaveService.guardianAuthoriseLeave(requireOrg(), requireBranch(), leaveId, request));
    }

    @PostMapping("/leave-requests/{leaveId}/review")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_LEAVE_REVIEW')")
    public ResponseEntity<LeaveResponse> reviewLeave(
            @PathVariable UUID leaveId, @RequestBody(required = false) LeaveDecisionRequest request) {
        return ResponseEntity.ok(rollCallAndLeaveService.reviewLeave(requireOrg(), requireBranch(), leaveId, request));
    }

    @PostMapping("/leave-requests/{leaveId}/approve")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_LEAVE_APPROVE')")
    public ResponseEntity<LeaveResponse> approveLeave(
            @PathVariable UUID leaveId, @RequestBody(required = false) LeaveDecisionRequest request) {
        return ResponseEntity.ok(rollCallAndLeaveService.approveLeave(requireOrg(), requireBranch(), leaveId, request));
    }

    @PostMapping("/leave-requests/{leaveId}/reject")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_LEAVE_APPROVE')")
    public ResponseEntity<LeaveResponse> rejectLeave(
            @PathVariable UUID leaveId, @RequestBody(required = false) LeaveDecisionRequest request) {
        return ResponseEntity.ok(rollCallAndLeaveService.rejectLeave(requireOrg(), requireBranch(), leaveId, request));
    }

    // ---------------- H4 Meals & Restricted Dietary ----------------
    @GetMapping("/meals/types")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_VIEW')")
    public ResponseEntity<List<MealTypeResponse>> listMealTypes() {
        return ResponseEntity.ok(mealService.listMealTypes(requireOrg(), requireBranch()));
    }

    @PostMapping("/meals/types")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_CONFIG_MANAGE')")
    public ResponseEntity<MealTypeResponse> createMealType(@Valid @RequestBody CreateMealTypeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mealService.createMealType(requireOrg(), requireBranch(), request));
    }

    @GetMapping("/meals/schedules")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_VIEW')")
    public ResponseEntity<List<MealScheduleResponse>> listMealSchedules() {
        return ResponseEntity.ok(mealService.listSchedules(requireOrg(), requireBranch()));
    }

    @PostMapping("/meals/schedules")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_CONFIG_MANAGE')")
    public ResponseEntity<MealScheduleResponse> createMealSchedule(@Valid @RequestBody CreateMealScheduleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mealService.createSchedule(requireOrg(), requireBranch(), request));
    }

    @GetMapping("/meals/plans")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_VIEW')")
    public ResponseEntity<List<MealPlanResponse>> listMealPlans() {
        return ResponseEntity.ok(mealService.listPlans(requireOrg(), requireBranch()));
    }

    @PostMapping("/meals/plans")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_CONFIG_MANAGE')")
    public ResponseEntity<MealPlanResponse> createMealPlan(@Valid @RequestBody CreateMealPlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mealService.createPlan(requireOrg(), requireBranch(), request));
    }

    @GetMapping("/meals/entitlements/{studentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_VIEW')")
    public ResponseEntity<List<MealEntitlementResponse>> listStudentEntitlements(@PathVariable UUID studentId) {
        return ResponseEntity.ok(mealService.listStudentEntitlements(requireOrg(), requireBranch(), studentId));
    }

    @PostMapping("/meals/entitlements")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_CONFIG_MANAGE')")
    public ResponseEntity<MealEntitlementResponse> grantEntitlement(@Valid @RequestBody GrantMealEntitlementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mealService.grantEntitlement(requireOrg(), requireBranch(), request));
    }

    @GetMapping("/meal-attendance")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_VIEW')")
    public ResponseEntity<List<MealAttendanceResponse>> listMealAttendance(@RequestParam LocalDate serviceDate) {
        return ResponseEntity.ok(mealService.listMealAttendance(requireOrg(), requireBranch(), serviceDate));
    }

    @PostMapping("/meal-attendance")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MEAL_ATTENDANCE_RECORD')")
    public ResponseEntity<MealAttendanceResponse> recordMealAttendance(
            @Valid @RequestBody RecordMealAttendanceRequest request,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mealService.recordMealAttendance(requireOrg(), requireBranch(), request, idempotencyKey));
    }

    @GetMapping("/dietary/{studentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_DIETARY_VIEW')")
    public ResponseEntity<List<DietaryRequirementResponse>> listDietary(@PathVariable UUID studentId) {
        return ResponseEntity.ok(mealService.listDietary(requireOrg(), requireBranch(), studentId));
    }

    @PostMapping("/dietary")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_DIETARY_MANAGE')")
    public ResponseEntity<DietaryRequirementResponse> createDietary(@Valid @RequestBody CreateDietaryRequirementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mealService.createDietary(requireOrg(), requireBranch(), request));
    }

    // ---------------- H5 Restricted Welfare ----------------
    @GetMapping("/welfare")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_WELFARE_VIEW')")
    public ResponseEntity<List<WelfareCaseSummaryResponse>> listWelfare() {
        return ResponseEntity.ok(welfareAndMaintenanceService.listWelfareCases(requireOrg(), requireBranch()));
    }

    @GetMapping("/welfare/{caseId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_WELFARE_VIEW')")
    public ResponseEntity<WelfareCaseDetailResponse> getWelfare(@PathVariable UUID caseId) {
        return ResponseEntity.ok(welfareAndMaintenanceService.getWelfareCase(requireOrg(), requireBranch(), caseId));
    }

    @PostMapping("/welfare")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_WELFARE_CREATE')")
    public ResponseEntity<WelfareCaseDetailResponse> createWelfare(@Valid @RequestBody CreateWelfareCaseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(welfareAndMaintenanceService.createWelfareCase(requireOrg(), requireBranch(), request));
    }

    @PatchMapping("/welfare/{caseId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_WELFARE_UPDATE')")
    public ResponseEntity<WelfareCaseDetailResponse> updateWelfare(
            @PathVariable UUID caseId, @Valid @RequestBody UpdateWelfareCaseRequest request) {
        return ResponseEntity.ok(welfareAndMaintenanceService.updateWelfareCase(requireOrg(), requireBranch(), caseId, request));
    }

    @PostMapping(value = "/welfare/{caseId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_WELFARE_ATTACHMENT_MANAGE')")
    public ResponseEntity<RestrictedAttachmentService.RestrictedMetadata> uploadWelfareAttachment(
            @PathVariable UUID caseId, @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(welfareAndMaintenanceService.uploadWelfareAttachment(requireOrg(), requireBranch(), caseId, file));
    }

    @GetMapping("/welfare/{caseId}/attachments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_WELFARE_ATTACHMENT_VIEW')")
    public ResponseEntity<List<RestrictedAttachmentService.RestrictedMetadata>> listWelfareAttachments(@PathVariable UUID caseId) {
        return ResponseEntity.ok(welfareAndMaintenanceService.listWelfareAttachments(requireOrg(), requireBranch(), caseId));
    }

    @GetMapping("/welfare/{caseId}/attachments/{attachmentId}/content")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_WELFARE_ATTACHMENT_VIEW')")
    public ResponseEntity<byte[]> downloadWelfareAttachment(@PathVariable UUID caseId, @PathVariable UUID attachmentId) {
        var content = welfareAndMaintenanceService.downloadWelfareAttachment(requireOrg(), requireBranch(), caseId, attachmentId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + content.fileName() + "\"")
                .contentType(MediaType.parseMediaType(content.contentType()))
                .body(content.bytes());
    }

    @GetMapping("/welfare/{caseId}/access-logs")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_WELFARE_VIEW')")
    public ResponseEntity<List<com.empuci.school_mgt_system.modules.hostel.entity.HostelWelfareAccessLog>> listWelfareAccessLogs(
            @PathVariable UUID caseId) {
        return ResponseEntity.ok(welfareAndMaintenanceService.listWelfareAccessLogs(requireOrg(), requireBranch(), caseId));
    }

    // ---------------- H5 Inspections & Maintenance ----------------
    @GetMapping("/inspections")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MAINTENANCE_VIEW')")
    public ResponseEntity<List<InspectionResponse>> listInspections() {
        return ResponseEntity.ok(welfareAndMaintenanceService.listInspections(requireOrg(), requireBranch()));
    }

    @PostMapping("/inspections")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_INSPECTION_MANAGE')")
    public ResponseEntity<InspectionResponse> recordInspection(@Valid @RequestBody CreateInspectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(welfareAndMaintenanceService.recordInspection(requireOrg(), requireBranch(), request));
    }

    @GetMapping("/maintenance")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MAINTENANCE_VIEW')")
    public ResponseEntity<List<MaintenanceResponse>> listMaintenance() {
        return ResponseEntity.ok(welfareAndMaintenanceService.listMaintenance(requireOrg(), requireBranch()));
    }

    @PostMapping("/maintenance")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MAINTENANCE_MANAGE')")
    public ResponseEntity<MaintenanceResponse> createMaintenance(@Valid @RequestBody CreateMaintenanceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(welfareAndMaintenanceService.createMaintenance(requireOrg(), requireBranch(), request));
    }

    @PatchMapping("/maintenance/{requestId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_MAINTENANCE_MANAGE')")
    public ResponseEntity<MaintenanceResponse> updateMaintenance(
            @PathVariable UUID requestId, @Valid @RequestBody UpdateMaintenanceRequest request) {
        return ResponseEntity.ok(welfareAndMaintenanceService.updateMaintenance(requireOrg(), requireBranch(), requestId, request));
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        return orgId;
    }

    private UUID requireBranch() {
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "X-Active-Branch header is required");
        return branchId;
    }
}
