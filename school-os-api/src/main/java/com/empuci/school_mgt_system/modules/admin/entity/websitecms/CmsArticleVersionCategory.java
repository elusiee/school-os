package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "cms_article_version_categories")
@IdClass(CmsArticleVersionCategory.Pk.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CmsArticleVersionCategory {

    @Id
    @Column(name = "article_version_id", nullable = false)
    private UUID articleVersionId;

    @Id
    @Column(name = "category_slug", nullable = false, length = 150)
    private String categorySlug;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(name = "category_name", nullable = false, length = 150)
    private String categoryName;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Pk implements Serializable {
        private UUID articleVersionId;
        private String categorySlug;
    }
}
