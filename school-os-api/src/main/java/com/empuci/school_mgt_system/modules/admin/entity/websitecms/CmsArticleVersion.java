package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cms_article_versions",
        uniqueConstraints = @UniqueConstraint(columnNames = {"article_id", "version_no"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"article"})
public class CmsArticleVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "article_id", nullable = false, updatable = false)
    private UUID articleId;

    @Column(name = "version_no", nullable = false, updatable = false)
    private Integer versionNo;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false, length = 300, updatable = false)
    private String title;

    @Column(nullable = false, length = 200, updatable = false)
    private String slug;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String excerpt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "blocks_json", nullable = false, columnDefinition = "jsonb", updatable = false)
    private String blocksJson;

    @Column(name = "cover_media_key", length = 255, updatable = false)
    private String coverMediaKey;

    @Column(name = "featured", nullable = false, updatable = false)
    private Boolean featured;

    @Column(name = "seo_title", length = 300, updatable = false)
    private String seoTitle;

    @Column(name = "seo_meta_description", columnDefinition = "TEXT", updatable = false)
    private String seoMetaDescription;

    @Column(name = "og_title", length = 300, updatable = false)
    private String ogTitle;

    @Column(name = "og_description", columnDefinition = "TEXT", updatable = false)
    private String ogDescription;

    @Column(name = "og_image", length = 500, updatable = false)
    private String ogImage;

    @Column(name = "canonical_url", length = 500, updatable = false)
    private String canonicalUrl;

    @Column(name = "is_indexable", nullable = false, updatable = false)
    private Boolean isIndexable;

    @Column(name = "author_name", length = 200, updatable = false)
    private String authorName;

    @Column(name = "author_admin_id", updatable = false)
    private UUID authorAdminId;

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @Column(name = "scheduled_at")
    private OffsetDateTime scheduledAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Column(name = "promoted_at")
    private OffsetDateTime promotedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id", insertable = false, updatable = false)
    @JsonIgnoreProperties({"publishedVersion", "draftVersion", "scheduledVersion"})
    private CmsArticle article;
}
