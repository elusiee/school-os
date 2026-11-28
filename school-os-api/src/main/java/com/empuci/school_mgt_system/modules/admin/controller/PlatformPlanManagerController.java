package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPlanRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPlanResponse;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPlanManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/plans")
@RequiredArgsConstructor
public class PlatformPlanManagerController {

    private final PlatformPlanManagerService planService;

    @GetMapping
    @PreAuthorize("hasAuthority('PLAN_VIEW')")
    public ResponseEntity<List<PlatformPlanResponse>> getAllPlans() {
        return ResponseEntity.ok(planService.getAllPlans());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PLAN_VIEW')")
    public ResponseEntity<PlatformPlanResponse> getPlanById(@PathVariable UUID id) {
        return ResponseEntity.ok(planService.getPlanById(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<PlatformPlanResponse> createPlan(
            @RequestBody @Valid PlatformPlanRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(planService.createPlan(request, adminId(principal)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<PlatformPlanResponse> updatePlan(
            @PathVariable UUID id,
            @RequestBody @Valid PlatformPlanRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(planService.updatePlan(id, request, adminId(principal)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<Void> deletePlan(
            @PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        planService.deletePlan(id, adminId(principal));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<Void> activatePlan(
            @PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        planService.updatePlanActivation(id, true, adminId(principal));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<Void> deactivatePlan(
            @PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        planService.updatePlanActivation(id, false, adminId(principal));
        return ResponseEntity.noContent().build();
    }

    private static UUID adminId(AdminAuthenticatedUser principal) {
        return principal == null ? null : principal.adminId();
    }
}
