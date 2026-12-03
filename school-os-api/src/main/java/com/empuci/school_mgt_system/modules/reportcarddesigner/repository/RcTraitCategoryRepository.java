package com.empuci.school_mgt_system.modules.reportcarddesigner.repository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcTraitCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RcTraitCategoryRepository extends JpaRepository<RcTraitCategory, UUID> {
    List<RcTraitCategory> findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(UUID organizationId);
    Optional<RcTraitCategory> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
