package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleVersionMediaRef;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CmsArticleVersionMediaRefRepository extends JpaRepository<CmsArticleVersionMediaRef, CmsArticleVersionMediaRef.Pk> {
    List<CmsArticleVersionMediaRef> findByArticleVersionId(UUID articleVersionId);
    boolean existsByMediaStorageKey(String mediaStorageKey);
}
