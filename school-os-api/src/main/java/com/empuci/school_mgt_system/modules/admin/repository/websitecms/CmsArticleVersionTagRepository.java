package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleVersionTag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CmsArticleVersionTagRepository extends JpaRepository<CmsArticleVersionTag, CmsArticleVersionTag.Pk> {
    List<CmsArticleVersionTag> findByArticleVersionIdOrderBySortOrderAsc(UUID articleVersionId);
}
