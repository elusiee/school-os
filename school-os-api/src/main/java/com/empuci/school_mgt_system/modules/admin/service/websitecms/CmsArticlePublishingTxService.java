package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticle;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleScheduleAttempt;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleVersion;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleScheduleAttemptRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleVersionRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleSlugRegistryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CmsArticlePublishingTxService {

    static final String CLAIMED = "CLAIMED";
    static final String SUCCEEDED = "SUCCEEDED";
    static final String FAILED = "FAILED";
    static final String EXPIRED = "EXPIRED";

    private final CmsArticleRepository articleRepository;
    private final CmsArticleVersionRepository versionRepository;
    private final CmsArticleScheduleAttemptRepository attemptRepository;
    private final CmsArticleSlugRegistryRepository slugRegistryRepository;
    private final CmsArticleService articleService;
    private final CmsAuditService auditService;

    @Transactional(transactionManager = "adminTransactionManager")
    public int recoverExpiredClaims(OffsetDateTime now, int maxAttemptsDefault) {
        List<CmsArticleScheduleAttempt> expired = attemptRepository.lockExpiredClaims(now);
        int count = 0;
        for (CmsArticleScheduleAttempt attempt : expired) {
            attempt.setStatus(EXPIRED);
            attempt.setCompletedAt(now);
            attempt.setOutcome(EXPIRED);
            attempt.setErrorMessage("Claim lease expired");
            attemptRepository.saveAndFlush(attempt);

            CmsArticle article = articleRepository.findById(attempt.getArticleId()).orElse(null);
            if (article == null) continue;
            int max = article.getScheduleMaxAttempts() == null ? maxAttemptsDefault : article.getScheduleMaxAttempts();
            long failures = attemptRepository.countFailedOrExpired(article.getId(), article.getScheduleRetryGeneration());
            if (failures >= max) {
                markScheduleFailed(article, attempt, "Max schedule attempts reached after expired claim", now);
            } else {
                // keep scheduled/published_scheduled for next pickup (no claim now)
                if (article.getCurrentPublishedVersionId() != null) article.setStatus(CmsArticleService.PUBLISHED_SCHEDULED);
                else article.setStatus(CmsArticleService.SCHEDULED);
                articleRepository.saveAndFlush(article);
            }
            count++;
        }
        return count;
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public List<UUID> claimDueArticles(OffsetDateTime now, int batchSize, int leaseSeconds, int maxAttemptsDefault) {
        List<CmsArticle> due = articleRepository.lockDueForScheduling(now, batchSize);
        List<UUID> claimed = new ArrayList<>();
        for (CmsArticle article : due) {
            try {
                if (attemptRepository.findByArticleIdAndStatus(article.getId(), CLAIMED).isPresent()) continue;
                int max = article.getScheduleMaxAttempts() == null ? maxAttemptsDefault : article.getScheduleMaxAttempts();
                long failures = attemptRepository.countFailedOrExpired(article.getId(), article.getScheduleRetryGeneration());
                if (failures >= max) {
                    markScheduleFailed(article, null, "Max schedule attempts reached", now);
                    continue;
                }
                CmsArticleVersion version = article.getScheduledVersionId() == null ? null : versionRepository.findById(article.getScheduledVersionId()).orElse(null);
                if (version == null) {
                    markScheduleFailed(article, null, "Scheduled version not found", now);
                    continue;
                }
                int attemptNo = attemptRepository.maxAttemptNo(article.getId(), article.getScheduleRetryGeneration()) + 1;
                CmsArticleScheduleAttempt attempt = new CmsArticleScheduleAttempt();
                attempt.setArticleId(article.getId());
                attempt.setScheduledVersionId(version.getId());
                attempt.setRetryGeneration(article.getScheduleRetryGeneration() == null ? 0 : article.getScheduleRetryGeneration());
                attempt.setAttemptNo(attemptNo);
                attempt.setStatus(CLAIMED);
                attempt.setClaimedBy("scheduler");
                attempt.setClaimedAt(now);
                attempt.setLeaseExpiresAt(now.plusSeconds(leaseSeconds));
                attempt.setScheduledAtSnapshot(article.getScheduledAt());
                attemptRepository.saveAndFlush(attempt);
                claimed.add(attempt.getId());
            } catch (Exception e) {
                log.warn("Failed to claim article {} for scheduling: {}", article.getId(), e.getMessage());
            }
        }
        return claimed;
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void promoteClaimedAttempt(UUID attemptId, OffsetDateTime now) {
        CmsArticleScheduleAttempt attempt = attemptRepository.findById(attemptId).orElseThrow();
        if (!CLAIMED.equals(attempt.getStatus())) return;
        if (attempt.getLeaseExpiresAt() != null && attempt.getLeaseExpiresAt().isBefore(now)) throw new IllegalStateException("Lease expired");

        CmsArticle article = articleRepository.findById(attempt.getArticleId()).orElseThrow();
        if (article.getScheduledVersionId() == null || !article.getScheduledVersionId().equals(attempt.getScheduledVersionId())) {
            throw new IllegalStateException("Scheduled version mismatch");
        }
        if (!Objects.equals(article.getScheduleRetryGeneration(), attempt.getRetryGeneration())) {
            throw new IllegalStateException("Retry generation mismatch");
        }
        CmsArticleVersion version = versionRepository.findById(attempt.getScheduledVersionId()).orElseThrow();

        articleService.promoteVersion(article, version, now, null);
        article.setScheduledVersionId(null);
        article.setScheduledAt(null);
        article.setStatus(CmsArticleService.PUBLISHED);
        article.setScheduleRetryGeneration(0);
        articleRepository.saveAndFlush(article);

        attempt.setStatus(SUCCEEDED);
        attempt.setOutcome(SUCCEEDED);
        attempt.setStartedAt(attempt.getStartedAt() == null ? now : attempt.getStartedAt());
        attempt.setCompletedAt(now);
        attemptRepository.saveAndFlush(attempt);

        Map<String, Object> details = new HashMap<>();
        details.put("articleId", article.getId().toString());
        details.put("versionId", version.getId().toString());
        details.put("slug", article.getSlug());
        details.put("retryGeneration", attempt.getRetryGeneration());
        details.put("attemptNo", attempt.getAttemptNo());
        auditService.logSystem("CMS_ARTICLE_SCHEDULE_PUBLISH", "cms_article", article.getId().toString(), details);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void recordFailure(UUID attemptId, String error, OffsetDateTime now, int maxAttemptsDefault) {
        CmsArticleScheduleAttempt attempt = attemptRepository.findById(attemptId).orElse(null);
        if (attempt == null) return;
        if (SUCCEEDED.equals(attempt.getStatus())) return;
        attempt.setStatus(FAILED);
        attempt.setOutcome(FAILED);
        attempt.setErrorMessage(error == null ? "Publish failed" : truncate(error, 4000));
        attempt.setStartedAt(attempt.getStartedAt() == null ? now : attempt.getStartedAt());
        attempt.setCompletedAt(now);
        attemptRepository.saveAndFlush(attempt);

        CmsArticle article = articleRepository.findById(attempt.getArticleId()).orElse(null);
        if (article == null) return;
        int max = article.getScheduleMaxAttempts() == null ? maxAttemptsDefault : article.getScheduleMaxAttempts();
        long failures = attemptRepository.countFailedOrExpired(article.getId(), attempt.getRetryGeneration());
        if (failures >= max) {
            markScheduleFailed(article, attempt, "Max schedule attempts reached", now);
        } else {
            // preserve existing published pointer and scheduled revision/time for retry
            if (article.getCurrentPublishedVersionId() != null) article.setStatus(CmsArticleService.PUBLISHED_SCHEDULED);
            else article.setStatus(CmsArticleService.SCHEDULED);
            articleRepository.saveAndFlush(article);
            auditFailure(article, attempt, "Schedule publish failed; will retry", now);
        }
    }

    private void markScheduleFailed(CmsArticle article, CmsArticleScheduleAttempt attempt, String message, OffsetDateTime now) {
        article.setStatus(CmsArticleService.SCHEDULE_FAILED);
        // keep scheduledVersionId/scheduledAt for manual retry; keep published pointer intact
        articleRepository.saveAndFlush(article);
        auditFailure(article, attempt, message, now);
    }

    private void auditFailure(CmsArticle article, CmsArticleScheduleAttempt attempt, String message, OffsetDateTime now) {
        Map<String, Object> details = new HashMap<>();
        details.put("articleId", article.getId().toString());
        details.put("slug", article.getSlug());
        details.put("status", article.getStatus());
        details.put("retryGeneration", attempt == null ? article.getScheduleRetryGeneration() : attempt.getRetryGeneration());
        if (attempt != null) {
            details.put("attemptId", attempt.getId().toString());
            details.put("attemptNo", attempt.getAttemptNo());
            details.put("versionId", attempt.getScheduledVersionId().toString());
        }
        details.put("error", truncate(message, 1000));
        details.put("at", now.toString());
        auditService.logSystem("CMS_ARTICLE_SCHEDULE_FAILED", "cms_article", article.getId().toString(), details);
    }

    private static String truncate(String s, int max) { return s == null ? null : (s.length() <= max ? s : s.substring(0, max)); }
}
