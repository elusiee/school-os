package com.empuci.school_mgt_system.modules.forms.repository;

import com.empuci.school_mgt_system.modules.forms.entity.FormTargetRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface FormTargetRoleRepository extends JpaRepository<FormTargetRole, UUID> {

    List<FormTargetRole> findByOrganizationIdAndFormId(UUID organizationId, UUID formId);

    List<FormTargetRole> findByOrganizationIdAndFormIdIn(UUID organizationId, Collection<UUID> formIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM FormTargetRole t WHERE t.organizationId = :organizationId AND t.formId = :formId")
    void deleteAllByOrganizationIdAndFormId(@Param("organizationId") UUID organizationId,
                                            @Param("formId") UUID formId);
}
