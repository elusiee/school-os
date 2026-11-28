package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformAuditLogResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/audit-logs")
@RequiredArgsConstructor
public class PlatformAuditLogController {

    private final PlatformAuditLogService auditLogService;

    @GetMapping
    @PreAuthorize("hasAuthority('AUDIT_LOG_VIEW')")
    public ResponseEntity<List<PlatformAuditLogResponse>> getPlatformLogs(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) UUID adminId,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) String resourceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        return ResponseEntity.ok(auditLogService.getPlatformAuditLogs(
                organizationId, action, success, adminId, resourceType, resourceId, from, to));
    }

    @GetMapping("/school/{organizationId}")
    @PreAuthorize("hasAuthority('AUDIT_LOG_VIEW')")
    public ResponseEntity<List<PlatformAuditLogResponse>> getSchoolTenantLogs(@PathVariable UUID organizationId) {
        return ResponseEntity.ok(auditLogService.getSchoolTenantAuditLogs(organizationId));
    }

    @GetMapping("/{id}/audit-logs")
    @PreAuthorize("hasAuthority('AUDIT_LOG_VIEW')")
    public ResponseEntity<List<PlatformAuditLogResponse>> getTenantAuditLogs(@PathVariable UUID id) {
        return ResponseEntity.ok(auditLogService.getSchoolTenantAuditLogs(id));
    }
}
