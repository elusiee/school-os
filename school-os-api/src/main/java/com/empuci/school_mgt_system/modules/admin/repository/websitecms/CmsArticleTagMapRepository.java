package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleTagMap;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CmsArticleTagMapRepository extends JpaRepository<CmsArticleTagMap, CmsArticleTagMap.Pk> {
    List<CmsArticleTagMap> findByArticleId(UUID articleId);
    boolean existsByTagId(UUID tagId);
    void deleteByArticleId(UUID articleId);
}
