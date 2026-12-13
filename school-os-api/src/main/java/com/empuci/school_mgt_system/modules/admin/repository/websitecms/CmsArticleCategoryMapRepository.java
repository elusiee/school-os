package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleCategoryMap;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CmsArticleCategoryMapRepository extends JpaRepository<CmsArticleCategoryMap, CmsArticleCategoryMap.Pk> {
    List<CmsArticleCategoryMap> findByArticleId(UUID articleId);
    boolean existsByCategoryId(UUID categoryId);
    void deleteByArticleId(UUID articleId);
}
