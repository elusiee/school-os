package com.empuci.school_mgt_system.modules.audit.service;

import com.empuci.school_mgt_system.modules.audit.dto.AuditLogResponse;
import com.empuci.school_mgt_system.modules.audit.entity.AuditLog;
import com.empuci.school_mgt_system.modules.audit.repository.AuditLogRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.security.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository logs;
    private final BranchRepository branches;

    @Transactional
    public void record(User actor, String action, String entityType, UUID entityId, String details) {
        if (actor == null || actor.getOrganization() == null) return;
        UUID tenantId = TenantContext.getOrganizationId();
        if (tenantId == null || !tenantId.equals(actor.getOrganization().getId())) return;
        UUID branchId = BranchContext.getBranchId();
        Branch branch = branchId == null
                ? null
                : branches.findByIdAndOrganizationId(branchId, actor.getOrganization().getId()).orElse(null);
        logs.save(AuditLog.builder()
                .organization(actor.getOrganization())
                .branch(branch)
                .actor(actor)
                .action(normalize(action))
                .entityType(normalize(entityType))
                .entityId(entityId)
                .details(details)
                .build());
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
            // Branch view: see logs from this branch AND org-wide (null-branch) logs
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.equal(root.get("branch").get("id"), branchId),
                    cb.isNull(root.get("branch"))));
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