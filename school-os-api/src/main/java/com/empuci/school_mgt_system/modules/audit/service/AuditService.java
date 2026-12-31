package com.empuci.school_mgt_system.modules.audit.service;

import com.empuci.school_mgt_system.modules.audit.dto.AuditLogResponse;
import com.empuci.school_mgt_system.modules.audit.entity.AuditLog;
import com.empuci.school_mgt_system.modules.audit.repository.AuditLogRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository logs;
    private final BranchRepository branches;
    private final OrganizationRepository organizations;

    @Transactional
    public void record(User actor, String action, String entityType, UUID entityId, String details) {
        record(actor, BranchContext.getBranchId(), action, entityType, entityId, details);
    }

    @Transactional
    public void record(User actor, UUID branchId, String action, String entityType, UUID entityId, String details) {
        if (actor == null || actor.getOrganization() == null) return;
        UUID tenantId = TenantContext.getOrganizationId();
        if (tenantId == null || !tenantId.equals(actor.getOrganization().getId())) return;
        Branch branch = branchId == null
                ? null
                : branches.findByIdAndOrganizationId(branchId, actor.getOrganization().getId()).orElse(null);
        logs.saveAndFlush(AuditLog.builder()
                .organization(actor.getOrganization())
                .branch(branch)
                .actor(actor)
                .action(normalize(action))
                .entityType(normalize(entityType))
                .entityId(entityId)
                .details(withRequestMetadata(AuditDetailSanitizer.sanitize(details)))
                .build());
    }

    /**
     * Explicit-organisation audit writer for background workers, outbox consumers, and
     * device-authenticated flows where {@link TenantContext} may not be bound (ADR-07).
     * Refuses to write if {@code organizationId} is null or {@code branchId} does not belong
     * to that organisation.
     */
    @Transactional
    public void recordForOrganization(
            UUID organizationId,
            UUID branchId,
            UUID actorUserId,
            String action,
            String entityType,
            UUID entityId,
            String details
    ) {
        if (organizationId == null) {
            return;
        }
        Organization org = organizations.findById(organizationId).orElse(null);
        if (org == null) {
            return;
        }
        Branch branch = null;
        if (branchId != null) {
            branch = branches.findByIdAndOrganizationId(branchId, organizationId).orElse(null);
            if (branch == null) {
                return;
            }
        }
        User actor = null;
        if (actorUserId != null) {
            actor = User.builder().id(actorUserId).organization(org).build();
        }
        logs.saveAndFlush(AuditLog.builder()
                .organization(org)
                .branch(branch)
                .actor(actor)
                .action(normalize(action))
                .entityType(normalize(entityType))
                .entityId(entityId)
                .details(withRequestMetadata(AuditDetailSanitizer.sanitize(details)))
                .build());
    }

    /**
     * Records a tenant audit entry without a school User actor (candidate/system events).
     * Requires tenant context (TenantContext.getOrganizationId()); refuses to write if missing.
     * If branchId is supplied, it must belong to the tenant; otherwise the record is not written.
     * Does not accept arbitrary organization IDs from callers.
     */
    @Transactional
    public void recordSystemEvent(UUID branchId, String action, String entityType, UUID entityId, String details) {
        UUID tenantId = TenantContext.getOrganizationId();
        if (tenantId == null) {
            return;
        }
        Organization org = organizations.findById(tenantId).orElse(null);
        if (org == null) {
            return;
        }
        Branch branch = null;
        if (branchId != null) {
            branch = branches.findByIdAndOrganizationId(branchId, tenantId).orElse(null);
            if (branch == null) {
                return;
            }
        }
        logs.saveAndFlush(AuditLog.builder()
                .organization(org)
                .branch(branch)
                .actor(null)
                .action(normalize(action))
                .entityType(normalize(entityType))
                .entityId(entityId)
                .details(withRequestMetadata(AuditDetailSanitizer.sanitize(details)))
                .build());
    }

    private String withRequestMetadata(String details) {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
            return details;
        }
        var request = servletAttributes.getRequest();
        String remoteAddress = request.getRemoteAddr();
        String userAgent = request.getHeader("User-Agent");
        if (userAgent != null) {
            userAgent = userAgent.replaceAll("[\\r\\n\\p{Cntrl}]", " ").trim();
            if (userAgent.length() > 512) userAgent = userAgent.substring(0, 512);
        }
        String metadata = "request_ip=" + Objects.toString(remoteAddress, "unknown")
                + "; user_agent=" + Objects.toString(userAgent, "unknown");
        return details == null || details.isBlank() ? metadata : details + "; " + metadata;
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> search(String action, String entityType,
                                         Instant from, Instant to, Pageable pageable) {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }

        UUID branchId = BranchContext.getBranchId();
        String normalizedAction = normalize(action);
        String normalizedEntityType = normalize(entityType);

        Specification<AuditLog> spec = (root, query, cb) ->
                cb.equal(root.get("organization").get("id"), orgId);

        if (branchId != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get("branch").get("id"), branchId));
        }
        // When branchId is null (org-wide viewer), no branch filter — same behavior as before

        if (normalizedAction != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get("action"), normalizedAction));
        }
        if (normalizedEntityType != null) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(root.get("entityType"), normalizedEntityType));
        }
        if (from != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.get("createdAt"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) ->
                    cb.lessThanOrEqualTo(root.get("createdAt"), to));
        }

        return logs.findAll(spec, pageable).map(this::response);
    }

    private AuditLogResponse response(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getBranch() == null ? null : log.getBranch().getId(),
                log.getActor() == null ? null : log.getActor().getId(),
                log.getAction(), log.getEntityType(), log.getEntityId(),
                log.getDetails(), log.getCreatedAt());
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase();
    }
}