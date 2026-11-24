package com.empuci.school_mgt_system.modules.forms.repository;

import com.empuci.school_mgt_system.modules.forms.entity.CustomFormField;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomFormFieldRepository extends JpaRepository<CustomFormField, UUID> {

    List<CustomFormField> findByOrganizationIdAndFormIdOrderBySortOrderAscIdAsc(UUID organizationId, UUID formId);

    Optional<CustomFormField> findByIdAndOrganizationIdAndFormId(UUID id, UUID organizationId, UUID formId);

    boolean existsByOrganizationIdAndFormIdAndFieldKey(UUID organizationId, UUID formId, String fieldKey);

    long countByOrganizationIdAndFormId(UUID organizationId, UUID formId);
}
