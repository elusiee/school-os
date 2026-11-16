package com.empuci.school_mgt_system.modules.forms.repository;

import com.empuci.school_mgt_system.modules.forms.entity.CustomForm;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.enums.FormStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Every lookup includes the organization, so a form id from another school simply is not found. */
public interface CustomFormRepository extends JpaRepository<CustomForm, UUID> {

    Optional<CustomForm> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<CustomForm> findByOrganizationIdAndPurpose(UUID organizationId, FormPurpose purpose);

    boolean existsByOrganizationIdAndSlug(UUID organizationId, String slug);

    long countByOrganizationIdAndPurpose(UUID organizationId, FormPurpose purpose);

    List<CustomForm> findByOrganizationIdAndPurposeOrderByCreatedAtDesc(UUID organizationId, FormPurpose purpose);

    List<CustomForm> findByOrganizationIdAndPurposeAndStatusOrderByTitleAsc(
            UUID organizationId, FormPurpose purpose, FormStatus status);

    /** Race-safe "create the built-in form if it is missing": two concurrent callers cannot both insert. */
    @Modifying
    @Query(value = "INSERT INTO custom_forms (organization_id, purpose, slug, title, status) "
            + "VALUES (:organizationId, :purpose, :slug, :title, 'PUBLISHED') ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int insertBuiltInIfAbsent(@Param("organizationId") UUID organizationId,
                              @Param("purpose") String purpose,
                              @Param("slug") String slug,
                              @Param("title") String title);
}
