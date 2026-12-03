package com.empuci.school_mgt_system.modules.reportcarddesigner.repository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcTrait;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RcTraitRepository extends JpaRepository<RcTrait, UUID> {
    List<RcTrait> findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(UUID organizationId);
    List<RcTrait> findByCategoryIdAndOrganizationIdOrderBySequenceAscNameAsc(UUID categoryId, UUID organizationId);
    Optional<RcTrait> findByIdAndOrganizationId(UUID id, UUID organizationId);
    boolean existsByCategoryId(UUID categoryId);
}
