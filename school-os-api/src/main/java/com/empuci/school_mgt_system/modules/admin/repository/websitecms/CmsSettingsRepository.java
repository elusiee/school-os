package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.Optional;

public interface CmsSettingsRepository extends JpaRepository<CmsSettings, String>, JpaSpecificationExecutor<CmsSettings> {

    Optional<CmsSettings> findByKey(String key);
}
