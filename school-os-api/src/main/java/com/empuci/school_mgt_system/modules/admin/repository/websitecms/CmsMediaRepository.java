package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsMedia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CmsMediaRepository extends JpaRepository<CmsMedia, UUID>, JpaSpecificationExecutor<CmsMedia> {

    Optional<CmsMedia> findByStorageKey(String storageKey);

    List<CmsMedia> findByIsPublished(boolean isPublished);

    @Query("SELECT m FROM CmsMedia m WHERE m.isPublished = TRUE ORDER BY m.createdAt DESC")
    List<CmsMedia> findPublishedOrdered();
}
