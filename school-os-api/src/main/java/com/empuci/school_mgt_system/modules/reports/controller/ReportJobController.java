package com.empuci.school_mgt_system.modules.reports.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.reports.dto.*;
import com.empuci.school_mgt_system.modules.reports.service.ReportJobService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/reports")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "reports", displayName = "reports")
public class ReportJobController {
    private final ReportJobService service;
    @PostMapping("/jobs")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_GENERATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "report_generation", displayName = "report generation")
    public ResponseEntity<ReportJobResponse> create(@Valid @RequestBody ReportJobRequest request) { return ResponseEntity.status(HttpStatus.ACCEPTED).body(service.create(request)); }
    @GetMapping("/jobs")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_VIEW')")
    public Page<ReportJobResponse> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) { return service.list(PageRequest.of(page, Math.min(size, 100))); }
    @GetMapping("/jobs/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_VIEW')")
    public ReportJobResponse get(@PathVariable UUID id) { return service.get(id); }
    @GetMapping("/jobs/{id}/export")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_EXPORT')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "report_export", displayName = "report export")
    public ResponseEntity<byte[]> export(@PathVariable UUID id) { return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=report-" + id + ".csv").contentType(MediaType.TEXT_PLAIN).body(service.export(id)); }
    @GetMapping("/jobs/{id}/print")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'REPORT_PRINT')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "report_export", displayName = "report export")
    public ResponseEntity<byte[]> print(@PathVariable UUID id) { return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=report-" + id + ".csv").contentType(MediaType.TEXT_PLAIN).body(service.print(id)); }
}
