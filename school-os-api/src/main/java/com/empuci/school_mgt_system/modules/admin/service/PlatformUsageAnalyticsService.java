package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformUsageResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformUsageAnalyticsService {

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private final EntityManager schoolEntityManager;

    /**
     * Aggregates usage telemetry statistics for a specific organization.
     */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public PlatformUsageResponse getUsageByOrganizationId(UUID organizationId) {

        /** @noinspection SqlResolve */
        long totalUsers = ((Number) schoolEntityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM users WHERE organization_id = :orgId")
                .setParameter("orgId", organizationId).getSingleResult()).longValue();

        /** @noinspection SqlResolve */
        long activeUsers = ((Number) schoolEntityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM users WHERE organization_id = :orgId AND is_active = true")
                .setParameter("orgId", organizationId).getSingleResult()).longValue();

        /** @noinspection SqlResolve */
        long totalStudents = ((Number) schoolEntityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM student_profiles WHERE organization_id = :orgId")
                .setParameter("orgId", organizationId).getSingleResult()).longValue();

        /** @noinspection SqlResolve */
        long totalBranches = ((Number) schoolEntityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM branches WHERE organization_id = :orgId")
                .setParameter("orgId", organizationId).getSingleResult()).longValue();

        /** @noinspection SqlResolve */
        long auditLogs = ((Number) schoolEntityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM audit_logs WHERE organization_id = :orgId")
                .setParameter("orgId", organizationId).getSingleResult()).longValue();

        /** @noinspection SqlResolve */
        long messages = ((Number) schoolEntityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM messages WHERE organization_id = :orgId")
                .setParameter("orgId", organizationId).getSingleResult()).longValue();

        /** @noinspection SqlResolve */
        long reportJobs = ((Number) schoolEntityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM report_jobs WHERE organization_id = :orgId")
                .setParameter("orgId", organizationId).getSingleResult()).longValue();

        return new PlatformUsageResponse(
                organizationId, totalUsers, activeUsers, totalStudents,
                totalBranches, auditLogs, messages, reportJobs
        );
    }

    /**
     * Compiles an analytical matrix of usage profiles across all tenants registered on the platform.
     */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    @SuppressWarnings("unchecked")
    public List<PlatformUsageResponse> getPlatformUsageStatistics() {
        /** @noinspection SqlResolve */
        List<UUID> organizationIds = schoolEntityManager.createNativeQuery(
                        "SELECT id FROM organizations")
                .getResultList();

        List<PlatformUsageResponse> statisticsList = new ArrayList<>();
        for (UUID orgId : organizationIds) {
            statisticsList.add(getUsageByOrganizationId(orgId));
        }
        return statisticsList;
    }
}
