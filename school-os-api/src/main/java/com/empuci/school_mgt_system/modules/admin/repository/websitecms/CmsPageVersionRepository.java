package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CmsPageVersionRepository extends JpaRepository<CmsPageVersion, UUID>, JpaSpecificationExecutor<CmsPageVersion> {

    List<CmsPageVersion> findByPageSlug(String pageSlug);

    Optional<CmsPageVersion> findByPageSlugAndVersionNo(String pageSlug, Integer versionNo);

    List<CmsPageVersion> findByPageSlugAndStatus(String pageSlug, String status);

    @Query("SELECT MAX(v.versionNo) FROM CmsPageVersion v WHERE v.pageSlug = :pageSlug")
    Integer maxVersionNo(@Param("pageSlug") String pageSlug);

    @Query("SELECT v FROM CmsPageVersion v WHERE v.pageSlug = :pageSlug AND v.status = 'PUBLISHED' ORDER BY v.versionNo DESC")
    List<CmsPageVersion> findPublishedByPageSlug(@Param("pageSlug") String pageSlug);
}
