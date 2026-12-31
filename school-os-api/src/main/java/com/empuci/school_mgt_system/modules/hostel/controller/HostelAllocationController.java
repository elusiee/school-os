package com.empuci.school_mgt_system.modules.hostel.controller;

import com.empuci.school_mgt_system.modules.hostel.dto.HostelDtos.*;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import com.empuci.school_mgt_system.modules.hostel.service.BoardingAllocationService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Hostel H2 boarding categories, effective-dated allocations, history, and atomic transfers.
 * Mounted under /{schoolSlug}/api/v1/hostel via WebConfig.
 */
@RestController
@RequestMapping("/hostel")
@RequiredArgsConstructor
public class HostelAllocationController {

    private final BoardingAllocationService allocationService;

    @GetMapping("/categories")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_VIEW')")
    public ResponseEntity<List<BoardingCategoryResponse>> listCategories() {
        return ResponseEntity.ok(allocationService.listCategories(requireOrg(), requireBranch()));
    }

    @PostMapping("/categories")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<BoardingCategoryResponse> createCategory(
            @Valid @RequestBody CreateBoardingCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(allocationService.createCategory(requireOrg(), requireBranch(), request));
    }

    @GetMapping("/allocations")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_VIEW')")
    public ResponseEntity<List<AllocationResponse>> listAllocations(
            @RequestParam(required = false) BoardingAllocationStatus status,
            @RequestParam(required = false) UUID studentId) {
        return ResponseEntity.ok(allocationService.listAllocations(requireOrg(), requireBranch(), status, studentId));
    }

    @PostMapping("/allocations")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_CREATE')")
    public ResponseEntity<AllocationResponse> createAllocation(
            @Valid @RequestBody CreateAllocationRequest request,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(allocationService.createAllocation(requireOrg(), requireBranch(), request, idempotencyKey));
    }

    @GetMapping("/allocations/{allocationId}/history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_VIEW')")
    public ResponseEntity<List<AllocationHistoryResponse>> history(@PathVariable UUID allocationId) {
        return ResponseEntity.ok(allocationService.history(requireOrg(), requireBranch(), allocationId));
    }

    @GetMapping("/students/{studentId}/transfers")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_VIEW')")
    public ResponseEntity<List<TransferResponse>> studentTransfers(@PathVariable UUID studentId) {
        return ResponseEntity.ok(allocationService.studentTransfers(requireOrg(), requireBranch(), studentId));
    }

    @PostMapping("/allocations/{allocationId}/submit")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_CREATE')")
    public ResponseEntity<AllocationResponse> submit(@PathVariable UUID allocationId) {
        return ResponseEntity.ok(allocationService.submit(requireOrg(), requireBranch(), allocationId));
    }

    @PostMapping("/allocations/{allocationId}/guardian-authorisation")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_APPROVE')")
    public ResponseEntity<AllocationResponse> guardianAuthorise(
            @PathVariable UUID allocationId, @Valid @RequestBody GuardianAuthorisationRequest request) {
        return ResponseEntity.ok(allocationService.recordGuardianAuthorisation(
                requireOrg(), requireBranch(), allocationId, request));
    }

    @PostMapping("/allocations/{allocationId}/approve")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_APPROVE')")
    public ResponseEntity<AllocationResponse> approve(@PathVariable UUID allocationId) {
        return ResponseEntity.ok(allocationService.approve(requireOrg(), requireBranch(), allocationId));
    }

    @PostMapping("/allocations/{allocationId}/activate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_APPROVE')")
    public ResponseEntity<AllocationResponse> activate(@PathVariable UUID allocationId) {
        return ResponseEntity.ok(allocationService.activate(requireOrg(), requireBranch(), allocationId));
    }

    @PostMapping("/allocations/{allocationId}/reject")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_APPROVE')")
    public ResponseEntity<AllocationResponse> reject(
            @PathVariable UUID allocationId, @Valid @RequestBody ReasonRequest request) {
        return ResponseEntity.ok(allocationService.reject(requireOrg(), requireBranch(), allocationId, request));
    }

    @PostMapping("/allocations/{allocationId}/cancel")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_END')")
    public ResponseEntity<AllocationResponse> cancel(
            @PathVariable UUID allocationId, @Valid @RequestBody ReasonRequest request) {
        return ResponseEntity.ok(allocationService.cancel(requireOrg(), requireBranch(), allocationId, request));
    }

    @PostMapping("/allocations/{allocationId}/extend")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_CORRECT')")
    public ResponseEntity<AllocationResponse> extend(
            @PathVariable UUID allocationId, @Valid @RequestBody ExtendAllocationRequest request) {
        return ResponseEntity.ok(allocationService.extend(requireOrg(), requireBranch(), allocationId, request));
    }

    @PostMapping("/allocations/{allocationId}/end")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_END')")
    public ResponseEntity<AllocationResponse> end(
            @PathVariable UUID allocationId, @Valid @RequestBody EndAllocationRequest request) {
        return ResponseEntity.ok(allocationService.end(requireOrg(), requireBranch(), allocationId, request));
    }

    @PostMapping("/allocations/{allocationId}/transfer")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_ALLOCATION_TRANSFER')")
    public ResponseEntity<TransferResponse> transfer(
            @PathVariable UUID allocationId,
            @Valid @RequestBody TransferAllocationRequest request,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(allocationService.transfer(requireOrg(), requireBranch(), allocationId, request, idempotencyKey));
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
