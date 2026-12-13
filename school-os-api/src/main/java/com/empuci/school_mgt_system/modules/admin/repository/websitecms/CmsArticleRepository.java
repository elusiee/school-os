package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CmsArticleRepository extends JpaRepository<CmsArticle, UUID> {
    Optional<CmsArticle> findBySlug(String slug);
    boolean existsBySlug(String slug);

    @org.springframework.data.jpa.repository.Query(value = """
            SELECT * FROM cms_articles
            WHERE status IN ('SCHEDULED','PUBLISHED_SCHEDULED')
              AND scheduled_version_id IS NOT NULL
              AND scheduled_at IS NOT NULL
              AND scheduled_at <= :now
              AND NOT EXISTS (SELECT 1 FROM cms_article_schedule_attempts a WHERE a.article_id = cms_articles.id AND a.status='CLAIMED')
            ORDER BY scheduled_at ASC
            FOR UPDATE SKIP LOCKED
            LIMIT :limit
            """, nativeQuery = true)
    java.util.List<CmsArticle> lockDueForScheduling(@org.springframework.data.repository.query.Param("now") java.time.OffsetDateTime now,
                                                    @org.springframework.data.repository.query.Param("limit") int limit);
}
