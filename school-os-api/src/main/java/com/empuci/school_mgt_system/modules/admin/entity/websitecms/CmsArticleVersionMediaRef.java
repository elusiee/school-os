package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cms_article_version_media_refs")
@IdClass(CmsArticleVersionMediaRef.Pk.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CmsArticleVersionMediaRef {

    @Id
    @Column(name = "article_version_id", nullable = false)
    private UUID articleVersionId;

    @Id
    @Column(name = "media_storage_key", nullable = false, length = 255)
    private String mediaStorageKey;

    @Id
    @Column(name = "usage", nullable = false, length = 10)
    private String usage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Pk implements Serializable {
        private UUID articleVersionId;
        private String mediaStorageKey;
        private String usage;
    }
}
