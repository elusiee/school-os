package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleTag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CmsArticleTagRepository extends JpaRepository<CmsArticleTag, UUID> {
    Optional<CmsArticleTag> findBySlug(String slug);
    boolean existsBySlug(String slug);
}
