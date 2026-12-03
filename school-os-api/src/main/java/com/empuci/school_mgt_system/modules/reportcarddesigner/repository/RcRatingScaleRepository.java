package com.empuci.school_mgt_system.modules.reportcarddesigner.repository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcRatingScale;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RcRatingScaleRepository extends JpaRepository<RcRatingScale, UUID> {
    List<RcRatingScale> findByOrganizationIdAndActiveTrueOrderByVersionNumberDesc(UUID organizationId);
    Optional<RcRatingScale> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<RcRatingScale> findByOrganizationIdAndNameOrderByVersionNumberDesc(UUID organizationId, String name);
}
