package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cms_pages")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties({"publishedVersion", "draftVersion"})
public class CmsPage {

    @Id
    @Column(nullable = false, length = 200)
    private String slug;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(length = 300)
    private String seoTitle;

    @Column(name = "seo_meta_description", columnDefinition = "TEXT")
    private String seoMetaDescription;

    @Column(name = "og_title", length = 300)
    private String ogTitle;

    @Column(name = "og_description", columnDefinition = "TEXT")
    private String ogDescription;

    @Column(name = "og_image", length = 500)
    private String ogImage;

    @Column(name = "canonical_url", length = 500)
    private String canonicalUrl;

    @Column(name = "is_indexable", nullable = false)
    private Boolean isIndexable;

    @Column(name = "current_published_version_id")
    private UUID currentPublishedVersionId;

    @Column(name = "current_draft_version_id")
    private UUID currentDraftVersionId;

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "current_published_version_id", insertable = false, updatable = false)
    @JsonIgnoreProperties({"page", "blocksJson"})
    private CmsPageVersion publishedVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "current_draft_version_id", insertable = false, updatable = false)
    @JsonIgnoreProperties({"page", "blocksJson"})
    private CmsPageVersion draftVersion;
}
