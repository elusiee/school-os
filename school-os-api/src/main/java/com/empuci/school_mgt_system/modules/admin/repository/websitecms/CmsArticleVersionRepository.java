package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CmsArticleVersionRepository extends JpaRepository<CmsArticleVersion, UUID> {
    List<CmsArticleVersion> findByArticleIdOrderByVersionNoDesc(UUID articleId);
    Optional<CmsArticleVersion> findByArticleIdAndVersionNo(UUID articleId, Integer versionNo);
    Optional<CmsArticleVersion> findTopByArticleIdOrderByVersionNoDesc(UUID articleId);
}
