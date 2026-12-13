package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "cms_page_media_refs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@IdClass(CmsPageMediaRefId.class)
public class CmsPageMediaRef {

    @Id
    @Column(name = "page_slug", nullable = false, length = 200)
    private String pageSlug;

    @Id
    @Column(name = "media_storage_key", nullable = false, length = 255)
    private String mediaStorageKey;

    @Column(name = "alt_override", length = 300)
    private String altOverride;

    @Column(name = "caption_override", length = 500)
    private String captionOverride;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "page_slug", insertable = false, updatable = false)
    private CmsPage page;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "media_storage_key", insertable = false, updatable = false)
    private CmsMedia media;
}
