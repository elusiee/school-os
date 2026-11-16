package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPlanRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPlanResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPlanManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
    public ResponseEntity<PlatformPlanResponse> createPlan(@RequestBody @Valid PlatformPlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(planService.createPlan(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<PlatformPlanResponse> updatePlan(
            @PathVariable UUID id,
            @RequestBody @Valid PlatformPlanRequest request) {
        return ResponseEntity.ok(planService.updatePlan(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<Void> deletePlan(@PathVariable UUID id) {
        planService.deletePlan(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<Void> activatePlan(@PathVariable UUID id) {
        planService.updatePlanActivation(id, true);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('PLAN_MANAGE')")
    public ResponseEntity<Void> deactivatePlan(@PathVariable UUID id) {
        planService.updatePlanActivation(id, false);
        return ResponseEntity.noContent().build();
    }
}
