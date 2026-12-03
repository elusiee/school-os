package com.empuci.school_mgt_system.modules.reportcarddesigner.repository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcTraitScore;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RcTraitScoreRepository extends JpaRepository<RcTraitScore, UUID> {
    List<RcTraitScore> findByStudentProfileIdAndTermIdAndOrganizationId(UUID studentId, UUID termId, UUID organizationId);
    List<RcTraitScore> findByTermIdAndOrganizationId(UUID termId, UUID organizationId);
    Optional<RcTraitScore> findByStudentProfileIdAndTermIdAndTraitIdAndOrganizationId(UUID studentId, UUID termId, UUID traitId, UUID organizationId);
}
