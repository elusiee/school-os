package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface CmsPageRepository extends JpaRepository<CmsPage, String>, JpaSpecificationExecutor<CmsPage> {

    Optional<CmsPage> findBySlug(String slug);

    List<CmsPage> findByStatus(String status);

    @Query("SELECT p FROM CmsPage p WHERE p.currentPublishedVersionId IS NOT NULL")
    List<CmsPage> findPublishedPages();

    @Query("SELECT p FROM CmsPage p WHERE p.status = 'ARCHIVED'")
    List<CmsPage> findArchivedPages();

    @Modifying
    @Query("UPDATE CmsPage p SET p.status = 'ARCHIVED', p.updatedAt = CURRENT_TIMESTAMP WHERE p.slug = :slug")
    void archiveBySlug(@Param("slug") String slug);
}
