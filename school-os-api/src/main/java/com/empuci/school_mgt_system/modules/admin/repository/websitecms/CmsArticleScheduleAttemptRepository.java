package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleScheduleAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CmsArticleScheduleAttemptRepository extends JpaRepository<CmsArticleScheduleAttempt, UUID> {
    List<CmsArticleScheduleAttempt> findByArticleIdOrderByClaimedAtDesc(UUID articleId);
    List<CmsArticleScheduleAttempt> findByArticleIdAndRetryGenerationOrderByAttemptNoAsc(UUID articleId, Integer retryGeneration);
    Optional<CmsArticleScheduleAttempt> findByArticleIdAndStatus(UUID articleId, String status);
    long countByArticleIdAndRetryGenerationAndStatus(UUID articleId, Integer retryGeneration, String status);

    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM cms_article_schedule_attempts WHERE status='CLAIMED' AND lease_expires_at < :now FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<CmsArticleScheduleAttempt> lockExpiredClaims(@org.springframework.data.repository.query.Param("now") java.time.OffsetDateTime now);

    @org.springframework.data.jpa.repository.Query(value = "SELECT COUNT(*) FROM cms_article_schedule_attempts WHERE article_id=:articleId AND retry_generation=:retryGeneration AND status IN ('FAILED','EXPIRED')", nativeQuery = true)
    long countFailedOrExpired(@org.springframework.data.repository.query.Param("articleId") UUID articleId, @org.springframework.data.repository.query.Param("retryGeneration") Integer retryGeneration);

    @org.springframework.data.jpa.repository.Query(value = "SELECT COALESCE(MAX(attempt_no),0) FROM cms_article_schedule_attempts WHERE article_id=:articleId AND retry_generation=:retryGeneration", nativeQuery = true)
    int maxAttemptNo(@org.springframework.data.repository.query.Param("articleId") UUID articleId, @org.springframework.data.repository.query.Param("retryGeneration") Integer retryGeneration);
}
