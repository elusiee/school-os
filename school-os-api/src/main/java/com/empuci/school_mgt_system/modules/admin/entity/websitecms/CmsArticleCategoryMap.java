package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cms_article_category_map")
@IdClass(CmsArticleCategoryMap.Pk.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CmsArticleCategoryMap {

    @Id
    @Column(name = "article_id", nullable = false)
    private UUID articleId;

    @Id
    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @CreationTimestamp
    @Column(name = "assigned_at", nullable = false, updatable = false)
    private OffsetDateTime assignedAt;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Pk implements Serializable {
        private UUID articleId;
        private UUID categoryId;
    }
}
