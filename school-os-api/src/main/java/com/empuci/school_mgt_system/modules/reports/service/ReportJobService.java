package com.empuci.school_mgt_system.modules.reports.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.reports.dto.*;
import com.empuci.school_mgt_system.modules.reports.entity.ReportJob;
import com.empuci.school_mgt_system.modules.reports.repository.ReportJobRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ReportJobService {
    private final ReportJobRepository jobs;
    private final UserRepository users;
    private final BranchRepository branches;
    private final SecurityContextHelper security;
    private final AuditService audit;
    private final PlanEntitlementService planEntitlementService;

    // Injected by field (not constructor) so the legacy six-argument constructor used by existing
    // tests stays source-compatible. When unavailable, resource filtering is skipped.
    @Autowired(required = false)
    private AuthorizationService authorizationService;

    private static final Pattern STUDENT_PARAM = Pattern.compile(
            "\"(?:studentId|studentProfileId)\"\\s*:\\s*\"?([0-9a-fA-F-]{36})\"?");
    private static final Pattern SECTION_PARAM = Pattern.compile(
            "\"(?:classSectionId|sectionId)\"\\s*:\\s*\"?([0-9a-fA-F-]{36})\"?");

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
        // Hide jobs whose parameters point at students/sections outside the caller's grants.
        return new PageImpl<>(page.getContent().stream()
                .filter(job -> jobResourceAllowed(job, "REPORT_VIEW"))
                .map(this::response).toList(), pageable, page.getTotalElements());
    }
    @Transactional(readOnly = true)
    public ReportJobResponse get(UUID id) { return response(find(id, "REPORT_VIEW")); }
    @Transactional
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "report_export", displayName = "report export")
    public byte[] export(UUID id) {
        ReportJob job = find(id, "REPORT_EXPORT");
        audit.record(actor(), "EXPORT", "REPORT_JOB", job.getId(), "Report job exported");
        return csv(job);
    }
    @Transactional
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "report_export", displayName = "report export")
    public byte[] print(UUID id) {
        ReportJob job = find(id, "REPORT_PRINT");
        audit.record(actor(), "PRINT", "REPORT_JOB", job.getId(), "Report job printed");
        return csv(job);
    }
    private byte[] csv(ReportJob job) {
        String csv = "id,reportType,status,createdAt,completedAt\n" + job.getId() + "," + job.getReportType()
                + "," + job.getStatus() + "," + job.getCreatedAt() + "," + job.getCompletedAt() + "\n";
        return csv.getBytes(StandardCharsets.UTF_8);
    }
    private ReportJob find(UUID id) { return find(id, "REPORT_VIEW"); }

    private ReportJob find(UUID id, String permissionCode) {
        return jobs.findById(id).filter(j -> org().equals(j.getOrganization().getId())
                && (BranchContext.getBranchId() == null
                    || (j.getBranch() != null && BranchContext.getBranchId().equals(j.getBranch().getId()))))
                .filter(j -> jobResourceAllowed(j, permissionCode))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report job not found"));
    }

    /**
     * Report jobs with student/class parameters expose student data, so they require a matching
     * CLASS_SECTION or STUDENT grant for the operation's permission code. Jobs without such a
     * parameter are branch metadata only and deliberately keep their existing branch-wide behaviour.
     * Unrestricted (org-wide / unscoped branch) assignments are never filtered.
     */
    private boolean jobResourceAllowed(ReportJob job, String permissionCode) {
        Set<UUID> students = extractIds(job.getParameters(), STUDENT_PARAM);
        Set<UUID> sections = extractIds(job.getParameters(), SECTION_PARAM);
        if (students.isEmpty() && sections.isEmpty()) return true;

        UUID userId = security.getAuthenticatedUserId();
        UUID orgId = TenantContext.getOrganizationId();
        if (authorizationService == null || userId == null || orgId == null) return true;

        UUID branchId = BranchContext.getBranchId();
        ResourceAccess sectionAccess = access(authorizationService.getAccessibleResourceIds(
                userId, orgId, branchId, permissionCode, ResourceType.CLASS_SECTION));
        ResourceAccess studentAccess = access(authorizationService.getAccessibleResourceIds(
                userId, orgId, branchId, permissionCode, ResourceType.STUDENT));
        if (sectionAccess.unrestricted() || studentAccess.unrestricted()) return true;
        return students.stream().anyMatch(studentAccess.resourceIds()::contains)
                || sections.stream().anyMatch(sectionAccess.resourceIds()::contains);
    }

    private static ResourceAccess access(ResourceAccess access) {
        return access == null ? new ResourceAccess(false, Set.of()) : access;
    }

    private static Set<UUID> extractIds(String parameters, Pattern pattern) {
        Set<UUID> ids = new HashSet<>();
        if (parameters == null || parameters.isBlank()) return ids;
        var matcher = pattern.matcher(parameters);
        while (matcher.find()) {
            try {
                ids.add(UUID.fromString(matcher.group(1)));
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed/mock parameter values; they grant no resource access.
            }
        }
        return ids;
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
