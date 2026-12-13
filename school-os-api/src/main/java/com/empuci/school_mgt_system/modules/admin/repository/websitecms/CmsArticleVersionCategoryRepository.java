package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleVersionCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CmsArticleVersionCategoryRepository extends JpaRepository<CmsArticleVersionCategory, CmsArticleVersionCategory.Pk> {
    List<CmsArticleVersionCategory> findByArticleVersionIdOrderBySortOrderAsc(UUID articleVersionId);
}
