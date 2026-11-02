package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformJobDetailResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformJobStatisticsResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformJob;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformJobManagerService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformJobDetailResponse> getJobsByStatus(String status) {
        List<PlatformJob> jobs = adminEntityManager.createQuery(
                        "SELECT j FROM PlatformJob j WHERE j.status = :status ORDER BY j.createdAt DESC", PlatformJob.class)
                .setParameter("status", status.toUpperCase())
                .getResultList();

        List<PlatformJobDetailResponse> list = new ArrayList<>();
        for (PlatformJob j : jobs) {
            list.add(mapToResponse(j));
        }
        return list;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformJobDetailResponse getJobById(UUID jobId) {
        PlatformJob j = adminEntityManager.find(PlatformJob.class, jobId);
        if (j == null) throw new IllegalArgumentException("Background worker job not found.");
        return mapToResponse(j);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformJobDetailResponse retryFailedJob(UUID jobId) {
        PlatformJob j = adminEntityManager.find(PlatformJob.class, jobId);
        if (j == null) throw new IllegalArgumentException("Background worker job not found.");

        // Reset the worker's transactional execution context markers
        j.setStatus("PENDING");
        j.setAttempts(0);
        j.setErrorMessage(null);
        j.setStartedAt(null);
        j.setCompletedAt(null);
        j.setUpdatedAt(OffsetDateTime.now());

        PlatformJob updated = adminEntityManager.merge(j);
        return mapToResponse(updated);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void cancelJob(UUID jobId) {
        adminEntityManager.createQuery(
                        "UPDATE PlatformJob j SET j.status = 'CANCELLED', j.updatedAt = :now WHERE j.id = :id AND j.status IN ('PENDING', 'RUNNING')")
                .setParameter("now", OffsetDateTime.now())
                .setParameter("id", jobId)
                .executeUpdate();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformJobStatisticsResponse getJobStatistics() {
        long total = ((Number) adminEntityManager.createQuery("SELECT COUNT(j) FROM PlatformJob j").getSingleResult()).longValue();
        long pending = ((Number) adminEntityManager.createQuery("SELECT COUNT(j) FROM PlatformJob j WHERE j.status = 'PENDING'").getSingleResult()).longValue();
        long running = ((Number) adminEntityManager.createQuery("SELECT COUNT(j) FROM PlatformJob j WHERE j.status = 'RUNNING'").getSingleResult()).longValue();
        long completed = ((Number) adminEntityManager.createQuery("SELECT COUNT(j) FROM PlatformJob j WHERE j.status = 'COMPLETED'").getSingleResult()).longValue();
        long failed = ((Number) adminEntityManager.createQuery("SELECT COUNT(j) FROM PlatformJob j WHERE j.status = 'FAILED'").getSingleResult()).longValue();
        long dlq = ((Number) adminEntityManager.createQuery("SELECT COUNT(j) FROM PlatformJob j WHERE j.status = 'DEAD_LETTER'").getSingleResult()).longValue();

        return new PlatformJobStatisticsResponse(total, pending, running, completed, failed, dlq);
    }

    private PlatformJobDetailResponse mapToResponse(PlatformJob j) {
        return new PlatformJobDetailResponse(
                j.getId(), j.getJobType(), j.getStatus(), j.getOrganizationId(),
                j.getAttempts(), j.getMaxAttempts(), j.getPayload(), j.getErrorMessage(),
                j.getStartedAt(), j.getCompletedAt(), j.getCreatedAt()
        );
    }
}
