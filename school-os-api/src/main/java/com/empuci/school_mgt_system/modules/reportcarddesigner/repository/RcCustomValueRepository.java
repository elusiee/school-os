package com.empuci.school_mgt_system.modules.reportcarddesigner.repository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcCustomValue;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RcCustomValueRepository extends JpaRepository<RcCustomValue, UUID> {
    List<RcCustomValue> findByOrganizationIdAndStudentProfileIdAndTermId(UUID organizationId, UUID studentId, UUID termId);
    List<RcCustomValue> findByOrganizationIdAndTermId(UUID organizationId, UUID termId);
    List<RcCustomValue> findByOrganizationIdAndTemplateVersionId(UUID organizationId, UUID templateVersionId);
    Optional<RcCustomValue> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
