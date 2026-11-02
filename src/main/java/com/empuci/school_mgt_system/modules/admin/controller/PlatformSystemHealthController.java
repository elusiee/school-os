package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSystemHealthResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSystemHealthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/system")
@RequiredArgsConstructor
public class PlatformSystemHealthController {

    private final PlatformSystemHealthService systemHealthService;

    @GetMapping("/health")
    @PreAuthorize("hasAuthority('SYSTEM_VIEW')")
    public ResponseEntity<PlatformSystemHealthResponse> getPlatformHealthDiagnostics() {
        return ResponseEntity.ok(systemHealthService.getSystemDiagnostics());
    }

    @GetMapping("/info")
    @PreAuthorize("hasAuthority('SYSTEM_VIEW')")
    public ResponseEntity<PlatformSystemHealthResponse> getPlatformInfoDiagnostics() {
        return ResponseEntity.ok(systemHealthService.getSystemDiagnostics());
    }
}
