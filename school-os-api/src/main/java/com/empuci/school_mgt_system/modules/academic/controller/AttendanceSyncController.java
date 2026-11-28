package com.empuci.school_mgt_system.modules.academic.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceSyncRequest;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSyncResponse;
import com.empuci.school_mgt_system.modules.academic.service.AttendanceSyncService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/attendance/sync")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "attendance", displayName = "attendance")
public class AttendanceSyncController {
    private final AttendanceSyncService syncService;

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ATTENDANCE_MARK')")
    public ResponseEntity<AttendanceSyncResponse> sync(@Valid @RequestBody AttendanceSyncRequest request) {
        AuthenticatedUser actor = (AuthenticatedUser) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
        return ResponseEntity.ok(syncService.sync(request, actor.userId()));
    }
}
