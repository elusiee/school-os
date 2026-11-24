package com.empuci.school_mgt_system.modules.reports.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.reports.dto.*;
import com.empuci.school_mgt_system.modules.reports.entity.ReportJob;
import com.empuci.school_mgt_system.modules.reports.repository.ReportJobRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReportJobService {
    private final ReportJobRepository jobs;
    private final UserRepository users;
    private final BranchRepository branches;
    private final SecurityContextHelper security;
    private final AuditService audit;
    private final PlanEntitlementService planEntitlementService;

    @Transactional
    public ReportJobResponse create(ReportJobRequest request) {
        User user = actor();
        planEntitlementService.assertFeatureAllowed(
                user.getOrganization().getId(),
                PlanEntitlementService.REPORT_GENERATION,
                "report generation"
        );
        ReportJob job = ReportJob.builder().organization(user.getOrganization()).branch(branch())
                .requestedBy(user).reportType(request.reportType().trim().toUpperCase())
                .parameters(request.parameters()).status(ReportJob.ReportStatus.COMPLETED).completedAt(Instant.now()).build();
        ReportJob saved = jobs.save(job);
        audit.record(user, "GENERATE", "REPORT_JOB", saved.getId(), "Report job generated");
        return response(saved);
    }
    @Transactional(readOnly = true)
    public Page<ReportJobResponse> list(Pageable pageable) {
        Page<ReportJob> page = BranchContext.getBranchId() == null
                ? jobs.findByOrganizationId(org(), pageable)
                : jobs.findByOrganizationIdAndBranchId(org(), BranchContext.getBranchId(), pageable);
        return page.map(this::response);
    }
    @Transactional(readOnly = true)
    public ReportJobResponse get(UUID id) { return response(find(id)); }
    @Transactional
    public byte[] export(UUID id) {
        ReportJob job = find(id);
        audit.record(actor(), "EXPORT", "REPORT_JOB", job.getId(), "Report job exported");
        return csv(job);
    }
    @Transactional
    public byte[] print(UUID id) {
        ReportJob job = find(id);
        audit.record(actor(), "PRINT", "REPORT_JOB", job.getId(), "Report job printed");
        return csv(job);
    }
    private byte[] csv(ReportJob job) {
        String csv = "id,reportType,status,createdAt,completedAt\n" + job.getId() + "," + job.getReportType()
                + "," + job.getStatus() + "," + job.getCreatedAt() + "," + job.getCompletedAt() + "\n";
        return csv.getBytes(StandardCharsets.UTF_8);
    }
    private ReportJob find(UUID id) {
        return jobs.findById(id).filter(j -> org().equals(j.getOrganization().getId())
                && (BranchContext.getBranchId() == null
                    || (j.getBranch() != null && BranchContext.getBranchId().equals(j.getBranch().getId()))))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report job not found"));
    }
    private User actor() { return users.findById(security.getAuthenticatedUserId()).filter(u -> org().equals(u.getOrganization().getId())).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found")); }
    private com.empuci.school_mgt_system.modules.organization.entity.Branch branch() {
        UUID id = BranchContext.getBranchId();
        return id == null ? null : branches.findByIdAndOrganizationId(id, org())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Active branch not found"));
    }
    private UUID org() { UUID id = TenantContext.getOrganizationId(); if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required"); return id; }
    private ReportJobResponse response(ReportJob j) { return new ReportJobResponse(j.getId(), j.getBranch() == null ? null : j.getBranch().getId(), j.getReportType(), j.getParameters(), j.getStatus(), j.getCreatedAt(), j.getCompletedAt()); }
}
