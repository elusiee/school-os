package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformInstalmentResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSubscriptionManagerService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Read-only operational view of academic-session instalments. No mutation endpoints. */
@RestController
@RequestMapping("/subscription-instalments")
@RequiredArgsConstructor
public class PlatformSubscriptionInstalmentController {

    private final PlatformSubscriptionManagerService subscriptionService;

    @GetMapping
    @PreAuthorize("hasAuthority('SUBSCRIPTION_VIEW')")
    public ResponseEntity<List<PlatformInstalmentResponse>> list(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) UUID subscriptionId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime dueFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime dueTo) {
        return ResponseEntity.ok(subscriptionService.getInstalments(
                organizationId, subscriptionId, status, dueFrom, dueTo));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_VIEW')")
    public ResponseEntity<PlatformInstalmentResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(subscriptionService.getInstalmentById(id));
    }
}
