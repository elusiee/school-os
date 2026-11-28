package com.empuci.school_mgt_system.modules.audit.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.audit.dto.AuditLogResponse;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/audit")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "audit_history", displayName = "audit history")
public class AuditController {
    private final AuditService service;

    @GetMapping("/logs")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'AUDIT_LOG_VIEW')")
    public Page<AuditLogResponse> logs(@RequestParam(required = false) String action,
                                       @RequestParam(required = false) String entityType,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        return service.search(action, entityType, from, to,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }
}
