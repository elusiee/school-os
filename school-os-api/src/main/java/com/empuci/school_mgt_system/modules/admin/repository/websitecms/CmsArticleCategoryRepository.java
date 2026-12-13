package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CmsArticleCategoryRepository extends JpaRepository<CmsArticleCategory, UUID> {
    Optional<CmsArticleCategory> findBySlug(String slug);
    boolean existsBySlug(String slug);
}
