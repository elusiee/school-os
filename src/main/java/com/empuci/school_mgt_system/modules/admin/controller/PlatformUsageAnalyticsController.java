package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformUsageResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformUsageAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/usage")
@RequiredArgsConstructor
public class PlatformUsageAnalyticsController {

    private final PlatformUsageAnalyticsService analyticsService;

    @GetMapping
    @PreAuthorize("hasAuthority('USAGE_VIEW')")
    public ResponseEntity<List<PlatformUsageResponse>> getGlobalUsageStatistics() {
        return ResponseEntity.ok(analyticsService.getPlatformUsageStatistics());
    }

    @GetMapping("/{organizationId}")
    @PreAuthorize("hasAuthority('USAGE_VIEW')")
    public ResponseEntity<PlatformUsageResponse> getUsageByOrganization(@PathVariable UUID organizationId) {
        return ResponseEntity.ok(analyticsService.getUsageByOrganizationId(organizationId));
    }

    @GetMapping("/statistics")
    @PreAuthorize("hasAuthority('USAGE_VIEW')")
    public ResponseEntity<List<PlatformUsageResponse>> getGlobalUsageStatisticsAlias() {
        return ResponseEntity.ok(analyticsService.getPlatformUsageStatistics());
    }

    @GetMapping("/{id}/usage")
    @PreAuthorize("hasAuthority('USAGE_VIEW')")
    public ResponseEntity<com.empuci.school_mgt_system.modules.admin.dto.response.PlatformUsageResponse> getTenantUsageData(
            @PathVariable UUID id,
            @Autowired com.empuci.school_mgt_system.modules.admin.service.PlatformUsageAnalyticsService usageService) {
        return ResponseEntity.ok(usageService.getUsageByOrganizationId(id));
    }

}
