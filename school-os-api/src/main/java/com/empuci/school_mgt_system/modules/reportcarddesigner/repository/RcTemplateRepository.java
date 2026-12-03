package com.empuci.school_mgt_system.modules.reportcarddesigner.repository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RcTemplateRepository extends JpaRepository<RcTemplate, UUID> {
    List<RcTemplate> findByOrganizationIdOrderByCreatedAtAsc(UUID organizationId);
    Optional<RcTemplate> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<RcTemplate> findByOrganizationIdAndBuiltInKey(UUID organizationId, String builtInKey);
    boolean existsByOrganizationIdAndActiveTrue(UUID organizationId);
}
