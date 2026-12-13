package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageMediaRef;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageMediaRefId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface CmsPageMediaRefRepository extends JpaRepository<CmsPageMediaRef, CmsPageMediaRefId>, JpaSpecificationExecutor<CmsPageMediaRef> {

    List<CmsPageMediaRef> findByPageSlug(String pageSlug);

    Optional<CmsPageMediaRef> findById(CmsPageMediaRefId id);

    @Query("SELECT COUNT(r) FROM CmsPageMediaRef r WHERE r.mediaStorageKey = :storageKey")
    long countByMediaStorageKey(@Param("storageKey") String storageKey);

    @Modifying
    @Query("DELETE FROM CmsPageMediaRef r WHERE r.mediaStorageKey = :storageKey")
    void deleteByMediaStorageKey(@Param("storageKey") String storageKey);

    @Modifying
    @Query("DELETE FROM CmsPageMediaRef r WHERE r.pageSlug = :pageSlug")
    void deleteByPageSlug(@Param("pageSlug") String pageSlug);
}
