package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformJobDetailResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformJobStatisticsResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformJobManagerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/jobs")
@RequiredArgsConstructor
public class PlatformJobManagerController {

    private final PlatformJobManagerService jobService;

    @GetMapping("/statistics")
    @PreAuthorize("hasAuthority('JOB_VIEW')")
    public ResponseEntity<PlatformJobStatisticsResponse> getStatistics() {
        return ResponseEntity.ok(jobService.getJobStatistics());
    }

    @GetMapping("/status/{status}")
    @PreAuthorize("hasAuthority('JOB_VIEW')")
    public ResponseEntity<List<PlatformJobDetailResponse>> getJobsByStatus(@PathVariable String status) {
        return ResponseEntity.ok(jobService.getJobsByStatus(status));
    }

    @GetMapping("/{jobId}")
    @PreAuthorize("hasAuthority('JOB_VIEW')")
    public ResponseEntity<PlatformJobDetailResponse> getJobById(@PathVariable UUID jobId) {
        return ResponseEntity.ok(jobService.getJobById(jobId));
    }

    @PostMapping("/{jobId}/retry")
    @PreAuthorize("hasAuthority('JOB_MANAGE')")
    public ResponseEntity<PlatformJobDetailResponse> retryJob(@PathVariable UUID jobId) {
        return ResponseEntity.ok(jobService.retryFailedJob(jobId));
    }

    @PostMapping("/{jobId}/cancel")
    @PreAuthorize("hasAuthority('JOB_MANAGE')")
    public ResponseEntity<Void> cancelJob(@PathVariable UUID jobId) {
        jobService.cancelJob(jobId);
        return ResponseEntity.noContent().build();
    }

    // Dead Letter Queue (DLQ) specific mapping sub-routes
    @GetMapping("/dlq")
    @PreAuthorize("hasAuthority('JOB_VIEW')")
    public ResponseEntity<List<PlatformJobDetailResponse>> getDeadLetterQueueJobs() {
        return ResponseEntity.ok(jobService.getJobsByStatus("DEAD_LETTER"));
    }
}
