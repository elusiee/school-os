package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlanResourceCreateRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlanResourceValueRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlanResourceResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPlanResourceService;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Manage the resource catalog and the resources attached to each plan. */
@RestController
@RequestMapping("/plan-resources")
@RequiredArgsConstructor
public class PlatformPlanResourceController {

    private final PlatformPlanResourceService service;

    @GetMapping
    @PreAuthorize("hasAuthority('PLAN_VIEW')")
    public ResponseEntity<List<PlanResourceResponse>> catalog(
            @RequestParam(required = false) UUID planId) {
        return ResponseEntity.ok(service.catalog(planId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<PlanResourceResponse> create(@Valid @RequestBody PlanResourceCreateRequest request,
                                                       @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createResource(request, adminId(principal)));
    }

    @PutMapping("/plans/{planId}/{code}")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<List<PlanResourceResponse>> assign(
            @PathVariable UUID planId,
            @PathVariable String code,
            @Valid @RequestBody PlanResourceValueRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(service.setPlanResource(planId, code, request.value(), adminId(principal)));
    }

    @DeleteMapping("/plans/{planId}/{code}")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<List<PlanResourceResponse>> remove(
            @PathVariable UUID planId, @PathVariable String code,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(service.removePlanResource(planId, code, adminId(principal)));
    }

    private static UUID adminId(AdminAuthenticatedUser principal) {
        return principal == null ? null : principal.adminId();
    }
}
