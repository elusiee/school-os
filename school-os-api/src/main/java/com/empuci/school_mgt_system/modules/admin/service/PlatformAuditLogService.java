package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformAuditLogResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAuditLog;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.TypedQuery;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PlatformAuditLogService {

    private final EntityManager adminEntityManager;
    private final EntityManager schoolEntityManager;

    @Autowired
    @Qualifier("adminTransactionManager")
    private PlatformTransactionManager adminTransactionManager;

    public PlatformAuditLogService(
            @Qualifier("adminEntityManagerFactory") EntityManagerFactory adminEmf,
            @Qualifier("schoolEntityManagerFactory") EntityManagerFactory schoolEmf
    ) {
        this.adminEntityManager = SharedEntityManagerCreator.createSharedEntityManager(adminEmf);
        this.schoolEntityManager = SharedEntityManagerCreator.createSharedEntityManager(schoolEmf);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void recordImpersonation(UUID adminId, UUID organizationId, UUID targetUserId,
                                    String ipAddress, String userAgent) {
        PlatformAuditLog auditLog = PlatformAuditLog.builder()
                .admin(adminEntityManager.getReference(PlatformAdmin.class, adminId))
                .organizationId(organizationId)
                .targetUserId(targetUserId)
                .action("IMPERSONATION_STARTED")
                .resourceType("ORGANIZATION")
                .resourceId(organizationId)
                .description("Platform administrator started a tenant impersonation session")
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .success(true)
                .metadata(Map.of("tokenType", "impersonation"))
                .build();
        adminEntityManager.persist(auditLog);
    }

    /**
     * Generic successful platform audit entry. Kept for all existing callers.
     */
    @Transactional(transactionManager = "adminTransactionManager")
    public void record(UUID adminId, UUID organizationId, UUID targetUserId, String action,
                       String resourceType, UUID resourceId, String description,
                       String ipAddress, String userAgent, Map<String, Object> metadata) {
        record(adminId, organizationId, targetUserId, action, resourceType, resourceId,
                description, ipAddress, userAgent, metadata, true);
    }

    /**
     * Generic platform audit entry with an explicit outcome.
     *
     * Successful entries join the caller's admin transaction so a failed mutation
     * cannot leave a false "success" audit behind, and an audit write failure
     * propagates and rolls the mutation back. Failed entries use REQUIRES_NEW so
     * they survive the rollback of the mutation they describe.
     */
    @Transactional(transactionManager = "adminTransactionManager")
    public void record(UUID adminId, UUID organizationId, UUID targetUserId, String action,
                       String resourceType, UUID resourceId, String description,
                       String ipAddress, String userAgent, Map<String, Object> metadata,
                       boolean success) {
        if (success || adminTransactionManager == null) {
            persistAudit(adminId, organizationId, targetUserId, action, resourceType, resourceId,
                    description, ipAddress, userAgent, metadata, success);
            return;
        }
        TransactionTemplate template = new TransactionTemplate(adminTransactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        template.executeWithoutResult(status -> persistAudit(adminId, organizationId, targetUserId,
                action, resourceType, resourceId, description, ipAddress, userAgent, metadata, false));
    }

    private void persistAudit(UUID adminId, UUID organizationId, UUID targetUserId, String action,
                              String resourceType, UUID resourceId, String description,
                              String ipAddress, String userAgent, Map<String, Object> metadata,
                              boolean success) {
        PlatformAuditLog.PlatformAuditLogBuilder builder = PlatformAuditLog.builder()
                .organizationId(organizationId)
                .targetUserId(targetUserId)
                .action(action)
                .resourceType(resourceType)
                .resourceId(resourceId)
                .description(description)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .success(success)
                .metadata(metadata);
        if (adminId != null) {
            builder.admin(adminEntityManager.getReference(PlatformAdmin.class, adminId));
        }
        adminEntityManager.persist(builder.build());
    }

    /**
     * Fetches central control plane logging events directly from platform_db.
     * LEFT JOIN (not INNER JOIN) so null-admin entries from tenant-side actions remain visible.
     */
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformAuditLogResponse> getPlatformAuditLogs(UUID orgId, String action, Boolean success) {
        return getPlatformAuditLogs(orgId, action, success, null, null, null, null, null);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformAuditLogResponse> getPlatformAuditLogs(UUID orgId, String action, Boolean success,
                                                               UUID adminId, String resourceType,
                                                               String resourceId, OffsetDateTime from,
                                                               OffsetDateTime to) {
        StringBuilder queryStr = new StringBuilder(
                "SELECT p FROM PlatformAuditLog p LEFT JOIN FETCH p.admin WHERE 1=1");

        if (orgId != null) queryStr.append(" AND p.organizationId = :orgId");
        if (action != null && !action.isBlank()) queryStr.append(" AND p.action = :action");
        if (success != null) queryStr.append(" AND p.success = :success");
        if (adminId != null) queryStr.append(" AND p.admin.id = :adminId");
        if (resourceType != null && !resourceType.isBlank()) queryStr.append(" AND p.resourceType = :resourceType");
        if (resourceId != null && !resourceId.isBlank()) queryStr.append(" AND p.resourceId = :resourceId");
        if (from != null) queryStr.append(" AND p.createdAt >= :from");
        if (to != null) queryStr.append(" AND p.createdAt <= :to");

        queryStr.append(" ORDER BY p.createdAt DESC");

        TypedQuery<PlatformAuditLog> query = adminEntityManager.createQuery(queryStr.toString(), PlatformAuditLog.class);

        if (orgId != null) query.setParameter("orgId", orgId);
        if (action != null && !action.isBlank()) query.setParameter("action", action);
        if (success != null) query.setParameter("success", success);
        if (adminId != null) query.setParameter("adminId", adminId);
        if (resourceType != null && !resourceType.isBlank()) query.setParameter("resourceType", resourceType);
        if (resourceId != null && !resourceId.isBlank()) {
            query.setParameter("resourceId", UUID.fromString(resourceId));
        }
        if (from != null) query.setParameter("from", from);
        if (to != null) query.setParameter("to", to);

        List<PlatformAuditLog> results = query.setMaxResults(100).getResultList();
        List<PlatformAuditLogResponse> dtoList = new ArrayList<>();

        for (PlatformAuditLog log : results) {
            dtoList.add(new PlatformAuditLogResponse(
                    log.getId(),
                    log.getAdmin() != null ? log.getAdmin().getId() : null,
                    log.getAdmin() != null ? log.getAdmin().getEmail() : null,
                    log.getOrganizationId(),
                    log.getTargetUserId(),
                    log.getAction(),
                    log.getResourceType(),
                    log.getResourceId(),
                    log.getDescription(),
                    log.getIpAddress(),
                    log.getUserAgent(),
                    log.getSuccess(),
                    log.getMetadata(),
                    log.getCreatedAt()
            ));
        }
        return dtoList;
    }

    /**
     * Cross-references specific internal database logs hosted inside school_db via Native Queries.
     */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    @SuppressWarnings("unchecked")
    public List<PlatformAuditLogResponse> getSchoolTenantAuditLogs(UUID organizationId) {
        String queryStr = "SELECT id, actor_id, action, entity_type, entity_id, details, created_at " +
                "FROM audit_logs WHERE organization_id = :orgId ORDER BY created_at DESC";

        List<Object[]> rawRows = schoolEntityManager.createNativeQuery(queryStr)
                .setParameter("orgId", organizationId)
                .setMaxResults(50)
                .getResultList();

        List<PlatformAuditLogResponse> dtoList = new ArrayList<>();
        for (Object[] row : rawRows) {
            OffsetDateTime createdAt = toOffsetDateTime(row[6]);

            dtoList.add(new PlatformAuditLogResponse(
                    (UUID) row[0],
                    null,
                    "SCHOOL_ACTOR_ID: " + row[1],
                    organizationId,
                    null,
                    (String) row[2],
                    (String) row[3],
                    (UUID) row[4],
                    (String) row[5],
                    null, null, true, null,
                    createdAt
            ));
        }
        return dtoList;
    }

    private OffsetDateTime toOffsetDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof OffsetDateTime odt) {
            return odt;
        }
        if (value instanceof Instant instant) {
            return OffsetDateTime.ofInstant(instant, ZoneId.systemDefault());
        }
        if (value instanceof Timestamp ts) {
            return OffsetDateTime.ofInstant(ts.toInstant(), ZoneId.systemDefault());
        }
        throw new IllegalStateException("Unsupported timestamp type: " + value.getClass().getName());
    }
}
