package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cms_article_slug_registry")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CmsArticleSlugRegistry {

    @Id
    @Column(nullable = false, length = 200)
    private String slug;

    @Column(name = "article_id", nullable = false)
    private UUID articleId;

    @Column(name = "published_version_id")
    private UUID publishedVersionId;

    @Column(name = "scheduled_version_id")
    private UUID scheduledVersionId;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
