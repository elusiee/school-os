package com.empuci.school_mgt_system.modules.gate.controller;

import com.empuci.school_mgt_system.modules.gate.dto.request.GateMovementRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateDismissalRestrictionRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateDismissalRestrictionPreviewRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentPickupRequirementRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ParentRelationshipReconciliationRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateParentRelationshipReconciliationResponse;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateRuleDisableRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateDismissalPolicyUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateSettingsUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ManualStudentDepartureRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupAuthorizeRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupCancelRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupExceptionalReleaseRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupReleaseRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupVerifyCredentialRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.SchoolDismissalUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentDismissalConfirmRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentDismissalPreviewRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentDismissalReinstatementRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentDismissalSuspensionRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateActivityPage;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateCampusEntryResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateDashboardStatsResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateEventResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateReportPage;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateReconciliationItem;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateDismissalRestrictionResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateDismissalRestrictionPreviewResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateSettingsResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateDismissalPolicyResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupReleaseReportRow;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupAuthorizationResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupCredentialResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupReleaseResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentDismissalConfirmationResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentDismissalPreviewResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentDismissalStateResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentPickupRequirementResponse;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventMethod;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.gate.enums.GateClassification;
import com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipStatus;
import com.empuci.school_mgt_system.modules.gate.service.GatePickupService;
import com.empuci.school_mgt_system.modules.gate.service.GatePolicyManagementService;
import com.empuci.school_mgt_system.modules.gate.service.GateService;
import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;

@RestController
@RequestMapping("/gate")
@RequiredArgsConstructor
@RequiresEntitlement(code = "gate", displayName = "Gate & student safety")
public class GateController {

    private final GateService gateService;
    private final GatePickupService gatePickupService;
    private final StudentDismissalService studentDismissalService;
    private final GatePolicyManagementService gatePolicyManagementService;

    @PostMapping("/arrivals")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_ARRIVAL_RECORD')")
    public ResponseEntity<GateEventResponse> recordArrival(@Valid @RequestBody GateMovementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(gateService.recordArrival(request, currentUserId()));
    }

    @PostMapping("/departures")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_DEPARTURE_RECORD')")
    public ResponseEntity<GateEventResponse> recordDeparture(@Valid @RequestBody GateMovementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(gateService.recordDeparture(request, currentUserId()));
    }

    @GetMapping("/campus")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_CAMPUS_VIEW', #p0)")
    public ResponseEntity<List<GateCampusEntryResponse>> campus(
            @RequestParam(required = false) UUID branchId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID classSectionId,
            @RequestParam(required = false) LocalDate date) {
        UUID resolvedBranchId = branchId == null ? BranchContext.getBranchId() : branchId;
        if (resolvedBranchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch context is required");
        }
        return ResponseEntity.ok(gateService.campus(resolvedBranchId, page, size, search, classSectionId, date));
    }

    @GetMapping(value = "/campus/{studentId}/photo", produces = {"image/png", "image/jpeg", "image/webp"})
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_CAMPUS_VIEW')")
    public ResponseEntity<byte[]> campusPhoto(@PathVariable UUID studentId) {
        var photo = gateService.campusPhoto(studentId);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(photo.contentType()))
                .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.bytes());
    }

    @PostMapping(value = "/pickups/student-photo", produces = {"image/png", "image/jpeg", "image/webp"})
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PICKUP_VERIFY')")
    public ResponseEntity<byte[]> verifiedPickupStudentPhoto(
            @Valid @RequestBody PickupVerifyCredentialRequest request) {
        PickupCredentialResponse credential = gatePickupService.verify(request, currentUserId());
        if (!"VALID".equals(credential.status()) || credential.studentProfileId() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student photo not found");
        }
        var photo = gateService.campusPhoto(credential.studentProfileId());
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(photo.contentType()))
                .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.bytes());
    }

    @GetMapping("/dashboard")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_DASHBOARD_VIEW', #p0)")
    public ResponseEntity<GateDashboardStatsResponse> dashboard(
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) LocalDate date) {
        UUID resolvedBranchId = branchId == null ? BranchContext.getBranchId() : branchId;
        if (resolvedBranchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch context is required");
        }
        return ResponseEntity.ok(gateService.dashboard(resolvedBranchId, date));
    }

    @GetMapping("/activity")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_HISTORY_VIEW', #p0)")
    public ResponseEntity<GateActivityPage> activity(
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) GateEventType eventType,
            @RequestParam(required = false) GateEventMethod method,
            @RequestParam(required = false) UUID studentId,
            @RequestParam(required = false) GateClassification classification,
            @RequestParam(required = false) UUID classSectionId,
            @RequestParam(required = false) String search) {
        UUID resolvedBranchId = branchId == null ? BranchContext.getBranchId() : branchId;
        if (resolvedBranchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch context is required");
        }
        return ResponseEntity.ok(gateService.activity(resolvedBranchId, from, to, page, size, eventType, method,
                studentId, classification, classSectionId, search));
    }

    @GetMapping("/late-arrivals")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_HISTORY_VIEW', #p0)")
    public ResponseEntity<List<GateEventResponse>> lateArrivals(
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) LocalDate date) {
        UUID resolvedBranchId = branchId == null ? BranchContext.getBranchId() : branchId;
        if (resolvedBranchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch context is required");
        }
        return ResponseEntity.ok(gateService.lateArrivals(resolvedBranchId, date));
    }

    @GetMapping("/reports/pickups")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_REPORT_VIEW', #p0)")
    public ResponseEntity<GateReportPage<PickupReleaseReportRow>> pickupReport(
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID classSectionId,
            @RequestParam(required = false) String search) {
        UUID resolvedBranchId = branchId == null ? BranchContext.getBranchId() : branchId;
        if (resolvedBranchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch context is required");
        }
        return ResponseEntity.ok(gateService.pickupReport(
                resolvedBranchId, fromDate, toDate, page, size, status, classSectionId, search));
    }

    @GetMapping("/reports/reconciliation")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_REPORT_VIEW', #p0)")
    public ResponseEntity<GateReportPage<GateReconciliationItem>> reconciliation(
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) LocalDate date,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID classSectionId) {
        UUID resolvedBranchId = branchId == null ? BranchContext.getBranchId() : branchId;
        if (resolvedBranchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch context is required");
        }
        return ResponseEntity.ok(gateService.reconciliation(
                resolvedBranchId, date, page, size, search, classSectionId));
    }

    @GetMapping("/settings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE', #p0)")
    public ResponseEntity<GateSettingsResponse> settings(@RequestParam(required = false) UUID branchId) {
        UUID resolvedBranchId = branchId == null ? BranchContext.getBranchId() : branchId;
        if (resolvedBranchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch context is required");
        }
        return ResponseEntity.ok(gateService.settings(resolvedBranchId));
    }

    @PatchMapping("/settings/{branchId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE', #p0)")
    public ResponseEntity<GateSettingsResponse> updateSettings(
            @PathVariable UUID branchId,
            @Valid @RequestBody GateSettingsUpdateRequest request) {
        return ResponseEntity.ok(gateService.updateSettings(branchId, request, currentUserId()));
    }

    @GetMapping("/settings/{branchId}/dismissal-policy")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE', #branchId)")
    public ResponseEntity<GateDismissalPolicyResponse> dismissalPolicy(@PathVariable UUID branchId) {
        return ResponseEntity.ok(studentDismissalService.policy(branchId));
    }

    @PutMapping("/settings/{branchId}/dismissal-policy")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE', #branchId)")
    public ResponseEntity<GateDismissalPolicyResponse> updateDismissalPolicy(
            @PathVariable UUID branchId,
            @Valid @RequestBody GateDismissalPolicyUpdateRequest request) {
        return ResponseEntity.ok(studentDismissalService.updatePolicy(branchId, request, currentUserId()));
    }

    @GetMapping("/students/{studentId}/dismissal-authorization")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'GATE_STUDENT_DISMISSAL_MANAGE', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId)")
    public ResponseEntity<StudentDismissalStateResponse> dismissalAuthorization(@PathVariable UUID studentId) {
        return ResponseEntity.ok(studentDismissalService.state(studentId));
    }

    @PutMapping("/students/{studentId}/dismissal-authorization")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'GATE_STUDENT_DISMISSAL_MANAGE', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId)")
    public ResponseEntity<StudentDismissalStateResponse> updateDismissalAuthorization(
            @PathVariable UUID studentId,
            @Valid @RequestBody SchoolDismissalUpdateRequest request) {
        return ResponseEntity.ok(studentDismissalService.updateSchoolDecision(
                studentId, request, currentUserId()));
    }

    @PostMapping("/students/{studentId}/dismissal-authorization/suspend")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'GATE_STUDENT_DISMISSAL_MANAGE', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId)")
    public ResponseEntity<StudentDismissalStateResponse> suspendDismissal(
            @PathVariable UUID studentId,
            @Valid @RequestBody StudentDismissalSuspensionRequest request) {
        return ResponseEntity.ok(studentDismissalService.suspend(studentId, request, currentUserId()));
    }

    @PostMapping("/students/{studentId}/dismissal-authorization/reinstate")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'GATE_STUDENT_DISMISSAL_MANAGE', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId)")
    public ResponseEntity<StudentDismissalStateResponse> reinstateDismissal(
            @PathVariable UUID studentId,
            @Valid @RequestBody StudentDismissalReinstatementRequest request) {
        return ResponseEntity.ok(studentDismissalService.reinstate(studentId, request, currentUserId()));
    }

    @PutMapping("/students/{studentId}/pickup-requirement")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'GATE_STUDENT_DISMISSAL_MANAGE', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId)")
    public ResponseEntity<UUID> updateStudentPickupRequirement(
            @PathVariable UUID studentId,
            @Valid @RequestBody StudentPickupRequirementRequest request) {
        var rule = gatePolicyManagementService.updateStudentPickupRequirement(
                studentId, request, currentUserId());
        return ResponseEntity.ok(rule == null ? null : rule.getId());
    }

    @GetMapping("/students/{studentId}/pickup-requirement")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'GATE_STUDENT_DISMISSAL_MANAGE', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId)")
    public ResponseEntity<StudentPickupRequirementResponse> studentPickupRequirement(
            @PathVariable UUID studentId) {
        return ResponseEntity.ok(gatePolicyManagementService.getStudentPickupRequirement(studentId));
    }

    @GetMapping("/dismissal-restrictions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE')")
    public ResponseEntity<List<GateDismissalRestrictionResponse>> listDismissalRestrictions() {
        return ResponseEntity.ok(gatePolicyManagementService.listDismissalRestrictions());
    }

    @PostMapping("/dismissal-restrictions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE')")
    public ResponseEntity<UUID> createDismissalRestriction(
            @Valid @RequestBody GateDismissalRestrictionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                gatePolicyManagementService.createDismissalRestriction(
                        request, currentUserId()).getId());
    }

    @PostMapping("/dismissal-restrictions/preview")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE')")
    public ResponseEntity<GateDismissalRestrictionPreviewResponse> previewDismissalRestriction(
            @Valid @RequestBody GateDismissalRestrictionPreviewRequest request) {
        return ResponseEntity.ok(
                gatePolicyManagementService.previewDismissalRestriction(request));
    }

    @PutMapping("/dismissal-restrictions/{ruleId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE')")
    public ResponseEntity<UUID> updateDismissalRestriction(
            @PathVariable UUID ruleId,
            @Valid @RequestBody GateDismissalRestrictionRequest request) {
        return ResponseEntity.ok(gatePolicyManagementService.updateDismissalRestriction(
                ruleId, request, currentUserId()).getId());
    }

    @PostMapping("/dismissal-restrictions/{ruleId}/disable")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE')")
    public ResponseEntity<Void> disableDismissalRestriction(
            @PathVariable UUID ruleId,
            @Valid @RequestBody GateRuleDisableRequest request) {
        gatePolicyManagementService.disableDismissalRestriction(
                ruleId, request.reason(), currentUserId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/parent-reconciliations")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE') and "
            + "@authorizationEvaluator.hasPermission(authentication, 'PARENT_VIEW')")
    public ResponseEntity<Page<GateParentRelationshipReconciliationResponse>> listParentReconciliations(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(
                gatePolicyManagementService.listParentRelationshipReconciliations(pageable));
    }

    @PostMapping("/students/{studentId}/parent-reconciliation/resolve")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE') and "
            + "@authorizationEvaluator.hasPermission(authentication, 'PARENT_VIEW')")
    public ResponseEntity<Void> resolveParentReconciliation(
            @PathVariable UUID studentId,
            @Valid @RequestBody ParentRelationshipReconciliationRequest request) {
        gatePolicyManagementService.resolveParentRelationship(
                studentId, request, currentUserId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/students/{studentId}/parent-reconciliation/flag/{status}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_SETTINGS_MANAGE')")
    public ResponseEntity<Void> flagParentReconciliation(
            @PathVariable UUID studentId,
            @PathVariable GateParentRelationshipStatus status,
            @Valid @RequestBody GateRuleDisableRequest request) {
        gatePolicyManagementService.flagParentRelationship(
                studentId, status, request.reason(), currentUserId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/dismissals/preview")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_DEPARTURE_RECORD')")
    public ResponseEntity<StudentDismissalPreviewResponse> previewStudentDismissal(
            @Valid @RequestBody StudentDismissalPreviewRequest request) {
        return ResponseEntity.ok(studentDismissalService.preview(request.token()));
    }

    @PostMapping("/dismissals/confirm")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_DEPARTURE_RECORD')")
    public ResponseEntity<StudentDismissalConfirmationResponse> confirmStudentDismissal(
            @Valid @RequestBody StudentDismissalConfirmRequest request) {
        return ResponseEntity.ok(studentDismissalService.confirmDeparture(request, currentUserId()));
    }

    @PostMapping("/dismissals/manual-confirm")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_DEPARTURE_RECORD')")
    public ResponseEntity<StudentDismissalConfirmationResponse> confirmManualStudentDeparture(
            @Valid @RequestBody ManualStudentDepartureRequest request) {
        return ResponseEntity.ok(
                studentDismissalService.confirmManualDeparture(request, currentUserId()));
    }

    @GetMapping(value = "/dismissals/students/{studentId}/photo", produces = {"image/png", "image/jpeg", "image/webp"})
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_DEPARTURE_RECORD')")
    public ResponseEntity<byte[]> dismissalStudentPhoto(@PathVariable UUID studentId) {
        var photo = studentDismissalService.photo(studentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.bytes());
    }

    @PostMapping("/pickups/authorize")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<PickupAuthorizationResponse> authorizePickup(@Valid @RequestBody PickupAuthorizeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(gatePickupService.authorize(request, currentUserId()));
    }

    @PostMapping("/pickups/authorizations/{authorizationId}/cancel")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<Void> cancelPickupAuthorization(
            @PathVariable UUID authorizationId,
            @Valid @RequestBody(required = false) PickupCancelRequest request) {
        gatePickupService.cancelAuthorization(authorizationId, request, currentUserId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pickups/verify")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PICKUP_VERIFY')")
    public ResponseEntity<PickupCredentialResponse> verifyPickup(@Valid @RequestBody PickupVerifyCredentialRequest request) {
        return ResponseEntity.ok(gatePickupService.verify(request, currentUserId()));
    }

    @PostMapping("/pickups/release")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PICKUP_RELEASE')")
    public ResponseEntity<PickupReleaseResponse> releasePickup(@Valid @RequestBody PickupReleaseRequest request) {
        return ResponseEntity.ok(gatePickupService.release(request, currentUserId(), BranchContext.getBranchId()));
    }

    @PostMapping("/pickups/exceptional-release")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PICKUP_EXCEPTIONAL_RELEASE')")
    public ResponseEntity<PickupReleaseResponse> exceptionalRelease(
            @Valid @RequestBody PickupExceptionalReleaseRequest request) {
        return ResponseEntity.ok(
                gatePickupService.exceptionalRelease(request, currentUserId(), BranchContext.getBranchId()));
    }

    private UUID currentUserId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof AuthenticatedUser user) {
            return user.userId();
        }
        return null;
    }
}
