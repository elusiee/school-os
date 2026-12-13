package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import java.io.Serializable;
import java.util.Objects;

public class CmsPageMediaRefId implements Serializable {

    private String pageSlug;
    private String mediaStorageKey;

    public CmsPageMediaRefId() {}

    public CmsPageMediaRefId(String pageSlug, String mediaStorageKey) {
        this.pageSlug = pageSlug;
        this.mediaStorageKey = mediaStorageKey;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CmsPageMediaRefId that)) return false;
        return Objects.equals(pageSlug, that.pageSlug) && Objects.equals(mediaStorageKey, that.mediaStorageKey);
    }

    @Override
    public int hashCode() {
        return Objects.hash(pageSlug, mediaStorageKey);
    }
}
