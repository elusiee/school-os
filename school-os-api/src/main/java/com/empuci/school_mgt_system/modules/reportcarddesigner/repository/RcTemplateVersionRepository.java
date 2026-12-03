package com.empuci.school_mgt_system.modules.reportcarddesigner.repository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcTemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RcTemplateVersionRepository extends JpaRepository<RcTemplateVersion, UUID> {
    List<RcTemplateVersion> findByTemplateIdAndOrganizationIdOrderByVersionNumberDesc(UUID templateId, UUID organizationId);
    Optional<RcTemplateVersion> findByTemplateIdAndVersionNumberAndOrganizationId(UUID templateId, int versionNumber, UUID organizationId);
    Optional<RcTemplateVersion> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
