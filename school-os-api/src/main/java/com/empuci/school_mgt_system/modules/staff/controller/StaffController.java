package com.empuci.school_mgt_system.modules.staff.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.staff.dto.*;
import com.empuci.school_mgt_system.modules.staff.service.StaffService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/staff")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "user_management", displayName = "user management")
public class StaffController {
    private final StaffService staffService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STAFF_VIEW')")
    public Page<StaffResponse> list(@RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return staffService.list(PageRequest.of(page, Math.min(size, 100)));
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STAFF_CREATE')")
    public ResponseEntity<StaffResponse> create(@Valid @RequestBody StaffCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(staffService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STAFF_UPDATE')")
    public StaffResponse update(@PathVariable UUID id, @Valid @RequestBody StaffUpdateRequest request) {
        return staffService.update(id, request);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STAFF_DELETE')")
    public StaffResponse deactivate(@PathVariable UUID id) {
        return staffService.deactivate(id);
    }

    @PostMapping("/{id}/roles")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STAFF_ASSIGN_ROLE')")
    public ResponseEntity<StaffRoleResponse> assignRole(
            @PathVariable UUID id, @Valid @RequestBody StaffRoleAssignmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(staffService.assignRole(id, request));
    }
}
