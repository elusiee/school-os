package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cms_articles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"publishedVersion", "draftVersion", "scheduledVersion"})
public class CmsArticle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String slug;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "current_published_version_id")
    private UUID currentPublishedVersionId;

    @Column(name = "current_draft_version_id")
    private UUID currentDraftVersionId;

    @Column(name = "scheduled_version_id")
    private UUID scheduledVersionId;

    @Column(name = "author_name", length = 200)
    private String authorName;

    @Column(name = "author_admin_id")
    private UUID authorAdminId;

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @Column(name = "scheduled_at")
    private OffsetDateTime scheduledAt;

    @Column(name = "archived_at")
    private OffsetDateTime archivedAt;

    @Column(name = "schedule_retry_generation", nullable = false)
    private Integer scheduleRetryGeneration;

    @Column(name = "schedule_max_attempts", nullable = false)
    private Integer scheduleMaxAttempts;

    @Version
    @Column(name = "row_version", nullable = false)
    private Long rowVersion;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "created_by")
    private UUID createdBy;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_published_version_id", insertable = false, updatable = false)
    @JsonIgnoreProperties({"article"})
    private CmsArticleVersion publishedVersion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_draft_version_id", insertable = false, updatable = false)
    @JsonIgnoreProperties({"article"})
    private CmsArticleVersion draftVersion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scheduled_version_id", insertable = false, updatable = false)
    @JsonIgnoreProperties({"article"})
    private CmsArticleVersion scheduledVersion;
}
