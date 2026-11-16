package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformDashboardResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;

import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.Status;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PlatformDashboardService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private final EntityManager schoolEntityManager;

    private final HealthEndpoint healthEndpoint;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformDashboardResponse getDashboardMetrics() {
        OffsetDateTime firstDayOfMonth = OffsetDateTime.now().withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);

        // 1. Gather Global Platform-Admin Layer Aggregations (admin_db)
        long totalOrgs = ((Number) adminEntityManager.createQuery("SELECT COUNT(s) FROM Subscription s").getSingleResult()).longValue();
        long activeOrgs = ((Number) adminEntityManager.createQuery("SELECT COUNT(s) FROM Subscription s WHERE s.status = 'ACTIVE'").getSingleResult()).longValue();
        long suspendedOrgs = ((Number) adminEntityManager.createQuery("SELECT COUNT(s) FROM Subscription s WHERE s.status = 'SUSPENDED'").getSingleResult()).longValue();
        long newRegistrations = ((Number) adminEntityManager.createQuery("SELECT COUNT(s) FROM Subscription s WHERE s.createdAt >= :start").setParameter("start", firstDayOfMonth).getSingleResult()).longValue();

        BigDecimal mtdRevenue = (BigDecimal) adminEntityManager.createQuery("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.status = 'SUCCESS' AND p.paidAt >= :start").setParameter("start", firstDayOfMonth).getSingleResult();
        long pendingPayments = ((Number) adminEntityManager.createQuery("SELECT COUNT(p) FROM Payment p WHERE p.status = 'PENDING'").getSingleResult()).longValue();
        long failedPayments = ((Number) adminEntityManager.createQuery("SELECT COUNT(p) FROM Payment p WHERE p.status = 'FAILED'").getSingleResult()).longValue();

        long failedJobs = ((Number) adminEntityManager.createQuery("SELECT COUNT(j) FROM PlatformJob j WHERE j.status = 'FAILED'").getSingleResult()).longValue();
        long runningJobs = ((Number) adminEntityManager.createQuery("SELECT COUNT(j) FROM PlatformJob j WHERE j.status = 'RUNNING'").getSingleResult()).longValue();

        // 2. Gather Cross-Tenant School Layer Metrics via Native Queries (school_db)
        // Corrected target lookup criteria to filter by the boolean is_active schema flag
        /** @noinspection SqlResolve */
        long totalUsers = ((Number) schoolEntityManager.createNativeQuery("SELECT COUNT(*) FROM users").getSingleResult()).longValue();

        /** @noinspection SqlResolve */
        long activeUsers = ((Number) schoolEntityManager.createNativeQuery("SELECT COUNT(*) FROM users WHERE is_active = true").getSingleResult()).longValue();

        /** @noinspection SqlResolve */
        long totalStudents = ((Number) schoolEntityManager.createNativeQuery("SELECT COUNT(*) FROM student_profiles").getSingleResult()).longValue();

        /** @noinspection SqlResolve */
        long totalBranches = ((Number) schoolEntityManager.createNativeQuery("SELECT COUNT(*) FROM branches").getSingleResult()).longValue();

        // 3. Assemble Platform Health Node Matrix via Spring Boot Actuator
        Map<String, String> healthMap = new HashMap<>();
        Status systemStatus = healthEndpoint.health().getStatus();
        healthMap.put("status", systemStatus.getCode());

        return PlatformDashboardResponse.builder()
                .totalOrganizations(totalOrgs)
                .activeOrganizations(activeOrgs)
                .suspendedOrganizations(suspendedOrgs)
                .newRegistrationsThisMonth(newRegistrations)
                .totalUsers(totalUsers)
                .activeUsers(activeUsers)
                .totalStudents(totalStudents)
                .totalBranches(totalBranches)
                .totalRevenueMtd(mtdRevenue)
                .pendingPaymentsCount(pendingPayments)
                .failedPaymentsCount(failedPayments)
                .failedJobsCount(failedJobs)
                .runningJobsCount(runningJobs)
                .systemHealth(healthMap)
                .build();
    }
}
