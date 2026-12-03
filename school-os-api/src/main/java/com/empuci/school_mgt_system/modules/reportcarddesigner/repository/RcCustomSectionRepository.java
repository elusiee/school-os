package com.empuci.school_mgt_system.modules.reportcarddesigner.repository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcCustomSection;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RcCustomSectionRepository extends JpaRepository<RcCustomSection, UUID> {
    List<RcCustomSection> findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(UUID organizationId);
    Optional<RcCustomSection> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
