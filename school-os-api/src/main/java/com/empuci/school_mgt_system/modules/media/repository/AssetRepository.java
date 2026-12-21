package com.empuci.school_mgt_system.modules.media.repository;

import com.empuci.school_mgt_system.modules.media.entity.Asset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AssetRepository extends JpaRepository<Asset, UUID> {

    /** The ONLY way the API loads an asset: the organization is part of the lookup. */
    Optional<Asset> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Query(value = """
        SELECT EXISTS (
            SELECT 1 FROM report_card_branch_signatories WHERE signature_asset_id = :assetId
            UNION ALL
            SELECT 1 FROM report_card_user_signatures WHERE signature_asset_id = :assetId
            UNION ALL
            SELECT 1 FROM term_results
             WHERE teacher_signature_asset_id = :assetId
                OR head_teacher_signature_asset_id = :assetId
                OR school_stamp_asset_id = :assetId
        )
        """, nativeQuery = true)
    boolean isReferencedByReportCard(@Param("assetId") UUID assetId);

    @Query(value = """
        SELECT EXISTS (
            SELECT 1 FROM question_bank_version_media WHERE asset_id = :assetId
        )
        """, nativeQuery = true)
    boolean isReferencedByQuestionBank(@Param("assetId") UUID assetId);

    @Query("SELECT COALESCE(SUM(a.sizeBytes), 0) FROM Asset a WHERE a.organizationId = :organizationId")
    long totalBytesForOrganization(@Param("organizationId") UUID organizationId);

    @Query("""
        SELECT COALESCE(SUM(a.sizeBytes), 0)
        FROM Asset a
        WHERE a.organizationId = :organizationId
          AND (a.branchId IS NULL OR a.branchId = :branchId)
        """)
    long totalBytesForOrganizationAndVisibleBranch(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);
}
