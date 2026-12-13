package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleSlugRegistry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CmsArticleSlugRegistryRepository extends JpaRepository<CmsArticleSlugRegistry, String> {
    Optional<CmsArticleSlugRegistry> findBySlug(String slug);
    List<CmsArticleSlugRegistry> findByArticleId(UUID articleId);
    Optional<CmsArticleSlugRegistry> findBySlugAndArticleId(String slug, UUID articleId);
}
