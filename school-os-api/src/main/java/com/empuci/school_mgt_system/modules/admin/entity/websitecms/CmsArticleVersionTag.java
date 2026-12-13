package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "cms_article_version_tags")
@IdClass(CmsArticleVersionTag.Pk.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CmsArticleVersionTag {

    @Id
    @Column(name = "article_version_id", nullable = false)
    private UUID articleVersionId;

    @Id
    @Column(name = "tag_slug", nullable = false, length = 100)
    private String tagSlug;

    @Column(name = "tag_id")
    private UUID tagId;

    @Column(name = "tag_name", nullable = false, length = 100)
    private String tagName;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Pk implements Serializable {
        private UUID articleVersionId;
        private String tagSlug;
    }
}
