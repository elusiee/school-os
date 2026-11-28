package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSubscriptionAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin dashboard analytics. WebConfig prefixes controllers in the admin
 * package with {@code /api/v1/admin}, so the effective endpoint is
 * {@code GET /api/v1/admin/subscription-analytics}.
 */
@RestController
@RequestMapping("/subscription-analytics")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('SUBSCRIPTION_VIEW')")
public class PlatformSubscriptionAnalyticsController {

    private final PlatformSubscriptionAnalyticsService analyticsService;

    @GetMapping
    public ResponseEntity<PlatformSubscriptionAnalyticsResponse> getSubscriptionAnalytics() {
        return ResponseEntity.ok(analyticsService.getAnalytics());
    }
}
